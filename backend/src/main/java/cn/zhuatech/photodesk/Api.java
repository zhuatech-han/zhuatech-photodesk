package cn.zhuatech.photodesk;

import static cn.zhuatech.photodesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-PhotoDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and enabled=1",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (u.customer() != "customer".equals(data.get("mode"))) throw new Problem(403, "请使用对应的登录入口");
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r, @RequestHeader(value = "X-PhotoDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    var u = current(r);
    return Map.of("user", u, "today", now().toLocalDate());
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-PhotoDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    var u = current(r);
    try {
      Object answer = book.command(u, data);
      if ("改密".equals(data.get("op"))) r.getSession().invalidate();
      return answer;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(data.get("op"), "");
      book.audit(
          u.login(),
          Book.OPS.contains(op) ? op : "请求",
          Objects.toString(data.get("id"), "").matches("[0-9]{1,9}") ? "ID " + data.get("id") : "—",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "名称、账号或交易已存在，请核对记录"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  @GetMapping("/menu")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object menu(
      HttpServletRequest r,
      @RequestParam String day,
      @RequestParam(defaultValue = "0") int project,
      @RequestParam(defaultValue = "0") int zoneid,
      @RequestParam(defaultValue = "0") int worker) {
    var u = current(r);
    u.require(u.customer() || u.admin());
    var date = Book.date(day);
    var p = book.one("select * from policy where id=1");
    var result = new LinkedHashMap<String, Object>();
    result.put("today", now().toLocalDate());
    result.put("days", p.get("days"));
    var zones = db.queryForList("select id,area,fee from zone where enabled=1 order by id");
    var services = db.queryForList("select * from service where enabled=1 order by id");
    result.put("zones", zones);
    result.put("services", services);
    if (u.admin())
      result.put(
          "staff", db.queryForList("select id,label from account where kind='tech' order by id"));
    if (services.isEmpty() || zones.isEmpty()) return result;
    int z = zoneid == 0 ? Book.n(zones.getFirst(), "id") : zoneid;
    int j = project == 0 ? Book.n(services.getFirst(), "id") : project;
    var team =
        db.queryForList(
            "select distinct a.id,a.label from account a join shift h on h.worker=a.id where a.enabled=1 and a.blocked=0 and h.enabled=1 and h.project=? and h.zoneid=? order by a.id",
            j,
            z);
    result.put("team", team);
    result.put(
        "gallery",
        db.queryForList(
            "select id,project,purpose,caption from sample where enabled=1 and project=? order by id desc limit 60",
            j));
    result.put("project", j);
    result.put("zoneid", z);
    var service = book.one("select * from service where id=? and enabled=1", j);
    var zone = book.one("select * from zone where id=? and enabled=1", z);
    var a = book.one("select balance,passes,points,scopeid,exempt from account where id=?", u.id());
    result.put("wallet", a);
    long fee = Book.amount(zone, "fee");
    result.put("total", Book.amount(service, "price") + fee);
    var slots = new ArrayList<Map<String, Object>>();
    for (var v : book.availability(p, service, z, worker, date, 0, u.id())) {
      var item = new LinkedHashMap<String, Object>();
      var slot = v.slot();
      item.put("opening", slot.opening());
      item.put("closing", slot.closing());
      item.put("state", slot.state());
      item.put("remain", slot.remain());
      item.put("watching", slot.watching());
      if (slot.remain() > 0)
        item.put(
            "deposit",
            book.deposit(p, service, fee, v.crew().getFirst(), Book.n(a, "exempt") == 1));
      slots.add(item);
    }
    result.put("slots", slots);
    return result;
  }

  @GetMapping(value = "/image/{id}", produces = "image/jpeg")
  public byte[] image(HttpServletRequest r, @PathVariable int id) {
    var u = current(r);
    var row =
        book.one(
            "select s.imagebytes from sample s join service j on j.id=s.project where s.id=?"
                + (u.admin() ? "" : " and s.enabled=1 and j.enabled=1"),
            id);
    return (byte[]) row.get("imagebytes");
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "") String day,
      @RequestParam(defaultValue = "月") String period,
      @RequestParam(defaultValue = "") String max,
      @RequestParam(defaultValue = "false") boolean export) {
    User u = current(r);
    u.require(
        u.admin()
            || Set.of("orders", "reviews", "notices").contains(kind)
            || u.customer() && kind.equals("ledger")
            || u.kind().equals("tech") && kind.equals("shifts"));
    if (export) u.require(u.admin() && Set.of("rank", "stats", "ledger", "orders").contains(kind));
    if (page < 1 || q.length() > 60) throw new Problem("查询条件无效");
    var args = new ArrayList<Object>();
    String sql, search, sort = "id desc";
    String summary = "count(*) total";
    switch (kind) {
      case "services" -> {
        sql = "select *,if(enabled,'启用','暂停') state from service";
        search = "concat_ws(' ',title,category)";
      }
      case "gallery" -> {
        sql =
            "select s.id,s.project,s.caption,s.purpose,s.enabled,s.revision,j.title,if(s.enabled,'启用','暂停') state from sample s join service j on s.project=j.id";
        search = "concat_ws(' ',caption,purpose,title)";
      }
      case "segments" -> {
        sql =
            "select s.*,j.title,if(s.enabled,'启用','暂停') state from segment s join service j on s.project=j.id";
        search = "title";
      }
      case "zones" -> {
        sql = "select *,if(enabled,'启用','暂停') state from zone";
        search = "area";
      }
      case "shifts" -> {
        sql =
            "select h.*,a.label technician,j.title,z.area,if(h.enabled,'启用','暂停') state from shift h join account a on h.worker=a.id join service j on h.project=j.id join zone z on h.zoneid=z.id"
                + (u.admin() ? "" : " where h.worker=" + u.id());
        search = "concat_ws(' ',technician,title,area)";
      }
      case "pauses" -> {
        sql =
            "select p.*,coalesce(a.label,'全部摄影师') technician,coalesce(j.title,'全部项目') title from pause_slot p left join account a on p.worker=a.id left join service j on p.project=j.id";
        search = "concat_ws(' ',title,technician)";
      }
      case "policy" -> {
        sql = "select * from policy";
        search = "charge";
      }
      case "accounts" -> {
        sql =
            "select id,label,login,kind,balance,points,passes,scopeid,shop,workdays,daymax,parallelmax,blocked,enabled,exempt,deposit,revision,if(enabled,if(blocked,'受限','启用'),'冻结') state from account where kind<>'admin'";
        search = "concat_ws(' ',login,label)";
      }
      case "orders" -> {
        String safe = u.admin() || u.customer() ? "1=1" : "b.state in ('已接单','已到店')";
        String restrict =
            u.admin()
                ? ""
                : u.customer()
                    ? " where b.customer=" + u.id()
                    : " where b.worker=" + u.id() + " and b.state not in ('待确认','待支付','已超时')";
        sql =
            "select b.id,b.title,b.stage,b.shots,b.day,b.opening,b.closing,concat(b.opening,'–',b.closing) span,b.area,b.state,a.label technician,b.price,b.fee,b.total,b.deposit,b.paid,b.returned,b.usedpoints,b.usedpass,if(b.state in ('已完成','已取消','爽约','已超时'),0,b.total-b.paid) tail,b.cancelmin,b.refund,b.fixedback,b.created,b.updated,if(b.state='待支付',b.expires,null) expires,b.revision,b.worker,if("
                + safe
                + ",b.contact,null) contact,if("
                + safe
                + ",b.phone,null) phone,if("
                + safe
                + ",b.preference,null) preference,if("
                + safe
                + ",b.memo,null) memo,b.question,f.id reviewed"
                + (u.customer() ? ",if(b.state in ('待接单','已接单'),b.code,null) code" : "")
                + (u.admin() ? ",c.login,c.label" : "")
                + " from booking b join account a on a.id=b.worker join account c on c.id=b.customer left join feedback f on f.booking=b.id"
                + restrict;
        search =
            "concat_ws(' ',id,title,technician,area,contact"
                + (u.admin() ? ",login,label" : "")
                + ")";
      }
      case "reviews" -> {
        sql =
            "select f.id,f.booking,b.title,a.label technician,f.stars,f.skill,f.liked,f.commentary,f.reply,f.revision,f.created,b.day from feedback f join booking b on b.id=f.booking join account a on a.id=b.worker where f.hidden=0"
                + (u.admin()
                    ? ""
                    : u.customer() ? " and b.customer=" + u.id() : " and b.worker=" + u.id());
        search = "concat_ws(' ',booking,title,technician,commentary)";
      }
      case "notices" -> {
        sql =
            "select id,content,created,date(created) day from notice where recipient="
                + (u.admin() ? 0 : u.id());
        search = "content";
      }
      case "audit" -> {
        sql = "select id,event,actor,target,result state,created,date(created) day from audit";
        search = "concat_ws(' ',event,actor,target)";
      }
      case "ledger" -> {
        sql =
            "select l.id,a.label,a.login,l.operation state,l.delta,l.balance,l.points,l.passes,l.cash,l.booking,l.memo,l.created,date(l.created) day from ledger l join account a on a.id=l.customer"
                + (u.admin() ? "" : " where l.customer=" + u.id());
        search = "concat_ws(' ',label,login,booking,memo)";
        summary += ",sum(delta) net,sum(cash) cash,sum(points) points,sum(passes) passes";
      }
      case "rank", "stats" -> {
        var dt = day.isBlank() ? now().toLocalDate() : Book.date(day);
        day = "";
        var start =
            switch (period) {
              case "年" -> dt.withDayOfYear(1);
              case "月" -> dt.withDayOfMonth(1);
              case "日", "时段" -> dt;
              default -> throw new Problem("统计周期无效");
            };
        var end =
            switch (period) {
              case "年" -> start.plusYears(1);
              case "月" -> start.plusMonths(1);
              default -> start.plusDays(1);
            };
        args.add(start);
        args.add(end);
        String totals =
            "count(b.id) orders,coalesce(sum(b.state='已完成'),0) done,coalesce(sum(b.state='爽约'),0) missed,coalesce(sum(if(b.state='已完成',b.total,0)),0) revenue";
        if (kind.equals("rank")) {
          sql =
              "select a.id,a.login,a.label,"
                  + totals
                  + " from account a left join booking b on a.id=b.customer and b.day>=? and b.day<? and b.state not in ('已超时','已取消','待支付') where a.kind='customer' group by a.id,a.login,a.label";
          search = "concat_ws(' ',login,label)";
        } else {
          String dim = period.equals("时段") ? ",b.opening" : "";
          sql =
              "select min(b.id) id,b.title,a.label technician"
                  + dim
                  + ","
                  + totals
                  + " from booking b join account a on a.id=b.worker where b.day>=? and b.day<? and b.state not in ('已超时','已取消','待支付') group by b.project,b.title,a.id,a.label"
                  + dim;
          search = "concat_ws(' ',title,technician)";
        }
        sort = "orders desc,id";
      }
      default -> throw new Problem("未知列表");
    }
    String from = " from (" + sql + ") v where 1=1";
    if (!q.isBlank()) {
      from += " and locate(?," + search + ")>0";
      args.add(q);
    }
    if (!day.isBlank()) {
      if (!Set.of("orders", "audit", "notices", "pauses", "ledger", "reviews").contains(kind))
        throw new Problem("无日期筛选");
      from += " and day=?";
      args.add(Book.date(day));
    }
    if (kind.equals("rank") && !max.isBlank()) {
      from += " and orders<=?";
      args.add(Book.number(Map.of("max", max), "max", 0, 999999));
    }
    if (!state.isBlank()) {
      if (!Set.of(
              "orders",
              "gallery",
              "segments",
              "services",
              "shifts",
              "zones",
              "accounts",
              "audit",
              "ledger")
          .contains(kind)) throw new Problem("无状态筛选");
      from += " and state=?";
      args.add(state);
    }
    var totals = db.queryForMap("select " + summary + from, args.toArray());
    int total = Book.n(totals, "total");
    page = Math.min(page, Math.max(1, (total + 9) / 10));
    if (export) {
      if (total > 10000) throw new Problem("请将结果筛选到一万行以内");
      return localize(db.queryForList("select *" + from + " order by " + sort, args.toArray()));
    }
    args.add((page - 1) * 10);
    return Map.of(
        "rows",
        localize(
            db.queryForList(
                "select *" + from + " order by " + sort + " limit 10 offset ?", args.toArray())),
        "summary",
        totals,
        "page",
        page);
  }

  private static List<Map<String, Object>> localize(List<Map<String, Object>> rows) {
    for (var row : rows)
      row.replaceAll(
          (key, v) ->
              v instanceof java.sql.Date d
                  ? d.toLocalDate()
                  : v instanceof java.sql.Timestamp t ? t.toLocalDateTime() : v);
    return rows;
  }
}
