package cn.zhuatech.photodesk;

import static cn.zhuatech.photodesk.Rules.*;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  private final JdbcTemplate db;
  private final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  static int n(Map<String, ?> r, String key) {
    return Integer.parseInt(r.get(key).toString());
  }

  static long amount(Map<String, ?> r, String key) {
    return Long.parseLong(r.get(key).toString());
  }

  static String s(Map<String, ?> r, String key) {
    return r.get(key).toString();
  }

  static void checkState(boolean ok, String msg) {
    if (!ok) throw new Problem(409, msg);
  }

  static int number(Map<String, String> d, String k, int min, int max) {
    String v = field(d, k, 9);
    if (!v.matches("[0-9]+") || Integer.parseInt(v) < min || Integer.parseInt(v) > max)
      throw new Problem(k + " 范围 " + min + "–" + max);
    return Integer.parseInt(v);
  }

  static LocalDate date(String v) {
    try {
      return LocalDate.parse(v);
    } catch (Exception e) {
      throw new Problem("日期无效");
    }
  }

  static String clock(Map<String, String> d, String key) {
    String v = field(d, key, 5);
    if (!v.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) throw new Problem("时间无效");
    return v;
  }

  static String optional(Map<String, String> d, String k, int max) {
    return d.get(k) == null || d.get(k).isBlank() ? "" : field(d, k, max);
  }

  Map<String, Object> one(String sql, Object... a) {
    var rows = db.queryForList(sql, a);
    if (rows.size() != 1) throw new Problem(404, "记录不存在");
    return rows.getFirst();
  }

  int count(String sql, Object... a) {
    return db.queryForObject(sql, Integer.class, a);
  }

  int last() {
    return count("select last_insert_id()");
  }

  User active(User u, boolean writing) {
    if (u == null
        || count(
                "select count(*) from account where id=? and enabled=1 and revision=?",
                u.id(),
                u.revision())
            != 1) throw new Problem(401, "请重新登录");
    return u;
  }

  void audit(String actor, String op, String target, String result) {
    db.update(
        "insert into audit(actor,event,target,result,created)values(?,?,?,?,?)",
        actor,
        op,
        target,
        result,
        now());
  }

  void tell(int recipient, String content) {
    db.update(
        "insert into notice(recipient,content,created) values(?,?,?)", recipient, content, now());
  }

  static final Set<String> OPS =
      Set.of(
          "保存时段", "保存样片", "保存项目", "新增账号", "修改档案", "重置密码", "改密", "入账", "保存门店", "保存排班", "临时停约",
          "恢复时段", "保存规则", "预约", "订阅", "退订", "回复", "删除点评", "支付", "确认预约", "改派", "接单", "到店核销", "完成结算",
          "爽约", "取消预约", "改约", "评价");

  static long price(Map<String, String> d, String k) {
    String v = field(d, k, 12);
    return v.equals("0") || v.matches("0[.]0{1,2}") ? 0 : money(v);
  }

  static String days(Map<String, String> d) {
    String v = field(d, "weekdays", 7);
    if (!v.matches("[1-7]+")) throw new Problem("星期请用 1 至 7 表示");
    return v;
  }

  static String end(Map<String, String> d) {
    String v = clock(d, "closing");
    if (v.compareTo(clock(d, "opening")) <= 0) throw new Problem("结束须晚于开始");
    return v;
  }

  static int flag(Map<String, String> d, String k) {
    return number(d, k, 0, 1);
  }

  void revision(Map<String, Object> r, Map<String, String> d) {
    checkState(n(r, "revision") == id(d, "revision"), "记录已变更，请刷新核对");
  }

  Map<String, Object> lock() {
    return one("select * from policy where id=1 for update");
  }

  @Transactional
  public Object command(User u, Map<String, String> d) {
    if (d.containsValue(null)) throw new Problem("参数不可为空");
    var p = lock();
    active(u, true);
    String op = field(d, "op", 24);
    int i = d.containsKey("id") ? id(d, "id") : 0;
    String token = null, hash = null;
    if (Set.of("入账", "预约").contains(op)) {
      token = field(d, "token", 48);
      if (!token.matches("[a-f0-9-]{32,48}")) throw new Problem("请刷新后提交");
      try {
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        new TreeMap<>(d)
            .forEach(
                (k, v) -> {
                  digest.update(
                      (k.length() + ":" + k + v.length() + ":" + v)
                          .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                });
        hash = HexFormat.of().formatHex(digest.digest());
      } catch (java.security.NoSuchAlgorithmException e) {
        throw new IllegalStateException(e);
      }
      var previous = db.queryForList("select * from request_log where token=?", token);
      if (!previous.isEmpty()) {
        var r = previous.getFirst();
        checkState(n(r, "actor") == u.id() && r.get("fingerprint").equals(hash), "请勿重复提交");
        return Map.of("id", r.get("ref"));
      }
    }
    switch (op) {
      case "保存项目" -> {
        u.require(u.admin());
        if (i > 0) revision(one("select * from service where id=?", i), d);
        long cost = price(d, "price"), pre = price(d, "deposit");
        checkState(pre <= cost, "定金超过项目价格");
        if (Arrays.stream(field(d, "variants", 120).split("/", -1))
            .anyMatch(v -> v.isBlank() || !v.equals(v.strip())))
          throw new Problem("请用 / 分隔非空选项，不留首尾空格");
        String stage = field(d, "stage", 2);
        if (!Set.of("拍摄", "选片").contains(stage)) throw new Problem("环节无效");
        int length = number(d, "duration", 15, 720);
        checkState(
            LocalTime.parse(end(d)).toSecondOfDay()
                    - LocalTime.parse(clock(d, "opening")).toSecondOfDay()
                >= length * 60,
            "时段不够完成一次预约");
        var args =
            new ArrayList<Object>(
                List.of(
                    field(d, "title", 40),
                    field(d, "category", 24),
                    stage,
                    number(d, "shots", 1, 999),
                    number(d, "daycap", 1, 9999),
                    field(d, "prompt", 30),
                    field(d, "variants", 120),
                    cost,
                    pre,
                    length,
                    clock(d, "opening"),
                    end(d),
                    days(d),
                    number(d, "capacity", 1, 1000),
                    number(d, "weekend", 0, 1000),
                    field(d, "question", 40),
                    flag(d, "mandatory"),
                    number(d, "charsmax", 1, 200),
                    field(d, "instructions", 200),
                    flag(d, "enabled")));
        String body =
            "title=?,category=?,stage=?,shots=?,daycap=?,prompt=?,variants=?,price=?,deposit=?,duration=?,opening=?,closing=?,weekdays=?,capacity=?,weekend=?,question=?,mandatory=?,charsmax=?,instructions=?,enabled=?";
        if (i > 0) args.add(i);
        db.update(
            i == 0
                ? "insert into service set " + body
                : "update service set " + body + ",revision=revision+1 where id=?",
            args.toArray());
        if (i == 0) i = last();
      }
      case "保存样片" -> {
        u.require(u.admin());
        int project = id(d, "project");
        one("select id from service where id=?", project);
        String purpose = field(d, "purpose", 10), caption = field(d, "caption", 50);
        if (!Set.of("作品", "广告封面", "须知封面").contains(purpose)) throw new Problem("用途无效");
        if (i > 0) revision(one("select revision from sample where id=?", i), d);
        int enabled = flag(d, "enabled");
        if (enabled == 1 && !purpose.equals("作品"))
          db.update(
              "update sample set enabled=0,revision=revision+1 where id<>? and project=? and purpose=?",
              i,
              project,
              purpose);
        if (i == 0) {
          byte[] bytes = jpeg(d.get("picture"));
          db.update(
              "insert into sample(project,purpose,caption,imagebytes,enabled) values(?,?,?,?,?)",
              project,
              purpose,
              caption,
              bytes,
              enabled);
          i = last();
        } else
          db.update(
              "update sample set project=?,purpose=?,caption=?,enabled=?,revision=revision+1 where id=?",
              project,
              purpose,
              caption,
              enabled,
              i);
      }
      case "保存时段" -> {
        u.require(u.admin());
        int j = id(d, "project");
        one("select id from service where id=?", j);
        if (i > 0) revision(one("select * from segment where id=?", i), d);
        String wd = days(d), begin = clock(d, "opening"), finish = end(d);
        int enabled = flag(d, "enabled"),
            normal = number(d, "capacity", 0, 1000),
            weekend = number(d, "weekend", 0, 1000);
        if (enabled == 1)
          for (String old :
              db.queryForList(
                  "select weekdays from segment where project=? and id<>? and opening<? and closing>? and enabled=1",
                  String.class,
                  j,
                  i,
                  finish,
                  begin)) checkState(wd.chars().noneMatch(c -> old.indexOf(c) >= 0), "同项目自定义时段重叠");
        if (i == 0) {
          db.update(
              "insert into segment(project,weekdays,opening,closing,capacity,weekend,enabled) values(?,?,?,?,?,?,?)",
              j,
              wd,
              begin,
              finish,
              normal,
              weekend,
              enabled);
          i = last();
        } else
          db.update(
              "update segment set project=?,weekdays=?,opening=?,closing=?,capacity=?,weekend=?,enabled=?,revision=revision+1 where id=?",
              j,
              wd,
              begin,
              finish,
              normal,
              weekend,
              enabled,
              i);
      }
      case "新增账号" -> {
        u.require(u.admin());
        String login = field(d, "login", 32), kind = field(d, "kind", 12);
        if (!login.matches("[a-z][a-z0-9_]{2,31}") || !Set.of("tech", "customer").contains(kind))
          throw new Problem("账号用小写字母开头，限 3–32 位字母、数字或下划线");
        db.update(
            "insert into account(login,label,passhash,kind,created,deposit)values(?,?,?,?,?,?)",
            login,
            field(d, "label", 32),
            encoder.encode(password(d.get("password"))),
            kind,
            now(),
            price(d, "deposit"));
        i = last();
      }
      case "修改档案", "重置密码", "改密" -> {
        if (op.equals("改密")) i = u.id();
        else u.require(u.admin() && i != u.id());
        var a = one("select * from account where id=?", i);
        if (op.equals("改密")) {
          if (!encoder.matches(field(d, "oldpassword", 72), s(a, "passhash")))
            throw new Problem("当前密码错误");
        } else revision(a, d);
        if (op.equals("修改档案")) {
          if (a.get("kind").equals("tech")) {
            String work = field(d, "workdays", 7);
            if (!work.matches("[1-7]+")) throw new Problem("出勤日限 1 至 7");
            db.update(
                "update account set workdays=?,daymax=?,parallelmax=? where id=?",
                work,
                number(d, "daymax", 1, 999),
                number(d, "parallelmax", 1, 50),
                i);
          }
          if (flag(d, "enabled") == 0 && a.get("kind").equals("tech"))
            checkState(
                count("select count(*) from booking where worker=? and " + LIVE, i) == 0,
                "请先完成或改派预约单");
          db.update(
              "update account set label=?,deposit=?,exempt=?,blocked=?,enabled=?,revision=revision+1 where id=?",
              field(d, "label", 32),
              price(d, "deposit"),
              flag(d, "exempt"),
              flag(d, "blocked"),
              flag(d, "enabled"),
              i);
        } else
          db.update(
              "update account set passhash=?,revision=revision+1 where id=?",
              encoder.encode(password(d.get("password"))),
              i);
      }
      case "入账" -> {
        u.require(u.admin());
        var a = one("select * from account where id=? and kind='customer'", i);
        int passes = number(d, "passes", 0, 9999),
            points = number(d, "points", 0, 999999),
            scope = number(d, "scopeid", 0, 99999999);
        long val = price(d, "amount");
        checkState(val + passes + points > 0, "入账不可为空");
        if (passes > 0) {
          int shop = number(d, "shop", 0, 99999999);
          if (shop > 0) one("select id from zone where id=?", shop);
          if (scope > 0) one("select id from service where id=?", scope);
          checkState(
              n(a, "scopeid") == scope && n(a, "shop") == shop
                  || n(a, "passes") == 0
                      && count(
                              "select count(*) from booking where customer=? and usedpass>0 and "
                                  + LIVE,
                              i)
                          == 0,
              "仍有其他范围的次卡");
          db.update("update account set scopeid=?,shop=? where id=?", scope, shop, i);
        }
        post(i, u.id(), null, "入账", val, points, passes, 0, field(d, "memo", 80));
      }
      case "保存门店" -> {
        u.require(u.admin());
        if (i == 0) {
          db.update(
              "insert into zone(area,fee,enabled)values(?,?,?)",
              field(d, "area", 40),
              price(d, "fee"),
              flag(d, "enabled"));
          i = last();
        } else {
          revision(one("select * from zone where id=?", i), d);
          db.update(
              "update zone set area=?,fee=?,enabled=?,revision=revision+1 where id=?",
              field(d, "area", 40),
              price(d, "fee"),
              flag(d, "enabled"),
              i);
        }
      }
      case "保存排班" -> {
        u.require(u.admin());
        int w = id(d, "worker"), z = id(d, "zoneid"), j = id(d, "project");
        one("select id from account where id=? and kind='tech'", w);
        one("select id from zone where id=?", z);
        one("select id from service where id=?", j);
        String days = days(d), begin = clock(d, "opening"), end = end(d);
        int enabled = flag(d, "enabled");
        if (i > 0) revision(one("select * from shift where id=?", i), d);
        if (enabled == 1) {

          for (String wd :
              db.queryForList(
                  "select weekdays from shift where id<>? and worker=? and project=? and zoneid=? and opening<? and closing>? and enabled=1",
                  String.class,
                  i,
                  w,
                  j,
                  z,
                  end,
                  begin)) checkState(days.chars().noneMatch(c -> wd.indexOf(c) >= 0), "同门店同项目排班重叠");
        }
        if (i == 0) {
          db.update(
              "insert into shift(worker,project,zoneid,weekdays,opening,closing,enabled)values(?,?,?,?,?,?,?)",
              w,
              j,
              z,
              days,
              begin,
              end,
              enabled);
          i = last();
        } else
          db.update(
              "update shift set worker=?,project=?,zoneid=?,weekdays=?,opening=?,closing=?,enabled=?,revision=revision+1 where id=?",
              w,
              j,
              z,
              days,
              begin,
              end,
              enabled,
              i);
      }
      case "临时停约" -> {
        u.require(u.admin());
        int w = number(d, "worker", 0, 9999999), j = number(d, "project", 0, 9999999);
        if (w > 0) one("select id from account where kind='tech' and id=?", w);
        if (j > 0) one("select id from service where id=?", j);
        db.update(
            "insert into pause_slot(worker,project,day,opening,closing)values(?,?,?,?,?)",
            w,
            j,
            date(d.get("day")),
            clock(d, "opening"),
            end(d));
        i = last();
      }
      case "恢复时段" -> {
        u.require(u.admin());
        checkState(db.update("delete from pause_slot where id=?", i) == 1, "已恢复");
        wake();
      }
      case "保存规则" -> {
        u.require(u.admin());
        revision(p, d);
        if (number(d, "days", 0, 90) == 0 && flag(d, "todayok") == 0)
          throw new Problem("仅当天模式须开放今天");
        String charge = field(d, "charge", 8);
        if (!Set.of("项目", "摄影师", "统一", "全款", "免定金", "场地费").contains(charge))
          throw new Problem("收费方式无效");
        db.update(
            "update policy set days=?,todayok=?,weekdays=?,daily=?,weekly=?,minutes=?,pending=?,approval=?,cardonly=?,charge=?,deposit=?,cancelmin=?,refund=?,fixedback=?,penalty=?,revision=revision+1 where id=1",
            number(d, "days", 0, 90),
            flag(d, "todayok"),
            days(d),
            number(d, "daily", 1, 99),
            number(d, "weekly", 1, 999),
            number(d, "minutes", 1, 1440),
            flag(d, "pending"),
            flag(d, "approval"),
            flag(d, "cardonly"),
            charge,
            price(d, "deposit"),
            number(d, "cancelmin", 0, 10080),
            number(d, "refund", 0, 100),
            price(d, "fixedback"),
            number(d, "penalty", 0, 99));
        i = 1;
      }
      case "预约", "订阅", "退订" -> {
        i = create(u, d, p, op);
      }
      case "回复", "删除点评" -> {
        u.require(u.admin());
        var f = one("select * from feedback where id=? and hidden=0", i);
        revision(f, d);
        if (op.equals("回复"))
          db.update(
              "update feedback set reply=?,revision=revision+1 where id=?",
              field(d, "reply", 200),
              i);
        else db.update("update feedback set hidden=1,revision=revision+1 where id=?", i);
      }
      case "支付", "确认预约", "改派", "接单", "到店核销", "完成结算", "爽约", "取消预约", "改约", "评价" ->
          handle(u, d, p, op, i);
      default -> throw new Problem("操作无效");
    }
    if (token != null) db.update("insert into request_log values(?,?,?,?)", token, u.id(), hash, i);
    audit(u.login(), op, "ID " + i, "成功");
    return Map.of("id", i);
  }

  static final String LIVE = "state not in ('已取消','已完成','爽约','已超时')";

  static boolean overlaps(String a, String b, String x, String y) {
    return a.compareTo(y) < 0 && b.compareTo(x) > 0;
  }

  static String plus(String v, int minutes) {
    return LocalTime.parse(v).plusMinutes(minutes).toString();
  }

  record Slot(String opening, String closing, int remain, String state, boolean watching) {}

  record Supply(Slot slot, List<Integer> crew) {}

  List<Supply> availability(
      Map<String, Object> p,
      Map<String, Object> j,
      int z,
      int w,
      LocalDate day,
      int except,
      int viewer) {
    int project = n(j, "id"), weekday = day.getDayOfWeek().getValue(), duration = n(j, "duration");
    String wd = "" + weekday;
    var t = now();
    var today = t.toLocalDate();
    var result = new ArrayList<Supply>();
    if (day.isBefore(today)
        || day.isAfter(today.plusDays(n(p, "days")))
        || day.equals(today) && n(p, "todayok") == 0
        || !s(p, "weekdays").contains(wd)
        || !s(j, "weekdays").contains(wd)
        || n(j, "enabled") == 0) return result;
    var shifts =
        db.queryForList(
            "select h.worker,h.opening,h.closing,a.daymax,a.parallelmax,a.workdays from shift h join account a on h.worker=a.id join zone z on h.zoneid=z.id where z.enabled=1 and h.enabled=1 and a.enabled=1 and a.blocked=0 and h.zoneid=? and h.project=? and (?=0 or h.worker=?) and locate(?,h.weekdays)>0 order by h.worker",
            z,
            project,
            w,
            w,
            wd);
    if (shifts.isEmpty()) return result;
    var busy =
        db.queryForList(
            "select project,worker,zoneid,opening,closing from booking where day=? and id<>? and state not in ('已取消','已超时')",
            day,
            except);
    var pauses =
        db.queryForList("select * from pause_slot where day=? and project in(0,?)", day, project);
    var watched =
        db.queryForList(
            "select opening from watch where day=? and customer=? and project=? and worker=? and zoneid=?",
            String.class,
            day,
            viewer,
            project,
            w,
            z);
    String key = weekday >= 6 ? "weekend" : "capacity";
    var windows =
        db.queryForList(
            "select opening,closing,capacity,weekend from segment where enabled=1 and project=? and locate(?,weekdays)>0 order by opening",
            project,
            wd);
    // Explicit windows replace the default grid for this weekday.
    if (windows.isEmpty())
      for (int m = LocalTime.parse(s(j, "opening")).toSecondOfDay() / 60;
          m + duration <= LocalTime.parse(s(j, "closing")).toSecondOfDay() / 60;
          m += duration) {
        String from = LocalTime.of(m / 60, m % 60).toString();
        windows.add(Map.of("opening", from, "closing", plus(from, duration), key, n(j, key)));
      }
    for (var window : windows) {
      String start = s(window, "opening"), finish = s(window, "closing");
      if (!day.atTime(LocalTime.parse(start)).isAfter(t)) continue;
      var pool = new LinkedHashSet<Integer>();
      int supply = 0;
      boolean staffed = false;
      for (var h : shifts) {
        int worker = n(h, "worker");
        if (!s(h, "workdays").contains(wd)
            || s(h, "opening").compareTo(start) > 0
            || s(h, "closing").compareTo(finish) < 0) continue;
        if (pauses.stream()
            .anyMatch(
                v ->
                    (n(v, "worker") == 0 || n(v, "worker") == worker)
                        && overlaps(start, finish, s(v, "opening"), s(v, "closing")))) continue;
        staffed = true;
        int remaining =
            room(busy, worker, project, z, start, finish, n(h, "daymax"), n(h, "parallelmax"));
        if (remaining > 0 && pool.add(worker)) supply += remaining;
      }
      boolean closed = !staffed || n(window, key) == 0;
      int remain =
          Math.min(
              supply, room(busy, 0, project, z, start, finish, n(j, "daycap"), n(window, key)));
      result.add(
          new Supply(
              new Slot(
                  start,
                  finish,
                  remain,
                  closed ? "停约" : remain == 0 ? "已满" : "可预约",
                  watched.contains(start)),
              new ArrayList<>(pool)));
    }
    return result;
  }

  // A photographer can share a slot only within one package and one studio.
  static int room(
      List<Map<String, Object>> busy,
      int worker,
      int project,
      int shop,
      String start,
      String finish,
      int daily,
      int concurrent) {
    int used = 0;
    for (var h : busy) {
      if (worker != 0 ? n(h, "worker") != worker : n(h, "project") != project) continue;
      daily--;
      if (overlaps(start, finish, s(h, "opening"), s(h, "closing"))) {
        if (worker != 0
            && (n(h, "project") != project
                || n(h, "zoneid") != shop
                || !start.equals(h.get("opening"))
                || !finish.equals(h.get("closing")))) return 0;
        used++;
      }
    }
    return Math.max(0, Math.min(daily, concurrent - used));
  }

  static byte[] jpeg(String value) {
    if (value == null || value.length() > 1400000) throw new Problem("请上传不超过 1 MB 的 JPEG");
    try {
      byte[] raw = Base64.getDecoder().decode(value);
      if (raw.length < 10 || raw.length > 1000000 || raw[0] != -1 || raw[1] != (byte) 216)
        throw new Problem("仅支持 JPEG");
      try (var input =
          new javax.imageio.stream.MemoryCacheImageInputStream(
              new java.io.ByteArrayInputStream(raw))) {
        var reader = javax.imageio.ImageIO.getImageReadersByFormatName("JPEG").next();
        try {
          reader.setInput(input);
          if (reader.getWidth(0) > 3200 || reader.getHeight(0) > 3200)
            throw new Problem("长边不超过 3200 像素");
          var image = reader.read(0);
          var stream = new java.io.ByteArrayOutputStream();
          if (!javax.imageio.ImageIO.write(image, "jpeg", stream)) throw new Problem("请使用 RGB 图片");
          return stream.toByteArray();
        } finally {
          reader.dispose();
        }
      }
    } catch (java.io.IOException | IllegalArgumentException e) {
      throw new Problem("图片无法读取");
    }
  }

  Supply slot(
      Map<String, Object> p,
      Map<String, Object> j,
      int z,
      int w,
      LocalDate day,
      String start,
      int except) {
    return availability(p, j, z, w, day, except, 0).stream()
        .filter(a -> a.slot.opening.equals(start))
        .findFirst()
        .orElseThrow(() -> new Problem(409, "该时段未开放或不在排班范围"));
  }

  void wake() {
    for (var a : db.queryForList("select * from watch where day>=?", now().toLocalDate())) {
      var j = one("select * from service where id=?", a.get("project"));
      var p = one("select * from policy where id=1");
      int w = n(a, "worker"), z = n(a, "zoneid"), c = n(a, "customer");
      LocalDate day = date(s(a, "day"));
      if (availability(p, j, z, w, day, 0, c).stream()
          .anyMatch(
              v ->
                  v.slot.watching
                      && v.slot.remain > 0
                      && v.slot.opening.equals(a.get("opening")))) {
        tell(c, j.get("title") + " · " + day + " " + a.get("opening") + " 已有空位，请重新预约");
        db.update(
            "delete from watch where customer=? and project=? and zoneid=? and worker=? and day=? and opening=?",
            c,
            j.get("id"),
            z,
            w,
            day,
            a.get("opening"));
      }
    }
  }

  void quota(Map<String, Object> p, int c, LocalDate day, String start, String finish, int except) {
    var a = one("select * from account where id=? and enabled=1 and kind='customer'", c);
    checkState(n(a, "blocked") == 0, "已限制预约");
    checkState(
        n(p, "cardonly") == 0
            || except > 0 && count("select count(*) from booking where id=? and paid>0", except) > 0
            || n(a, "passes") > 0
            || amount(a, "balance") > 0,
        "仅限持卡客户");
    checkState(
        count(
                "select count(*) from booking where customer=? and id<>? and day=? and opening<? and closing>? and "
                    + LIVE,
                c,
                except,
                day,
                finish,
                start)
            == 0,
        "已有同时段预约");
    String base =
        "select count(*) from booking where customer=? and id<>? and state not in ('已取消','已超时')"
            + (n(p, "pending") == 0 ? " and state<>'待支付'" : "");
    checkState(count(base + " and day=?", c, except, day) < n(p, "daily"), "超过每日次数");
    var mon = day.minusDays(day.getDayOfWeek().getValue() - 1);
    checkState(
        count(base + " and day>=? and day<?", c, except, mon, mon.plusWeeks(1)) < n(p, "weekly"),
        "超过每周次数");
  }

  long deposit(Map<String, Object> p, Map<String, Object> j, long fee, int w, boolean exempt) {
    long total = amount(j, "price") + fee;
    return exempt
        ? 0
        : Math.min(
            total,
            switch (s(p, "charge")) {
              case "全款" -> total;
              case "免定金" -> 0L;
              case "场地费" -> fee;
              case "统一" -> amount(p, "deposit");
              case "摄影师" -> amount(one("select deposit from account where id=?", w), "deposit");
              default -> amount(j, "deposit");
            });
  }

  int create(User u, Map<String, String> d, Map<String, Object> p, String op) {
    u.require(u.customer() || u.admin());
    int c =
        u.customer()
            ? u.id()
            : n(
                one(
                    "select id from account where login=? and kind='customer'",
                    field(d, "login", 32)),
                "id");
    if (u.customer()) u.require(!d.containsKey("login"));
    int j = id(d, "project"), w = number(d, "worker", 0, 99999999), z = id(d, "zoneid");
    var day = date(d.get("day"));
    String start = clock(d, "opening");
    if (op.equals("退订")) {
      db.update(
          "delete from watch where customer=? and project=? and zoneid=? and worker=? and day=? and opening=?",
          c,
          j,
          z,
          w,
          day,
          start);
      return j;
    }
    var project = one("select * from service where id=? and enabled=1", j);
    var zone = one("select * from zone where id=? and enabled=1", z);
    var supply = slot(p, project, z, w, day, start, 0);
    if (op.equals("订阅")) {
      u.require(u.customer());
      checkState(supply.slot.state.equals("已满"), "仅满约可订阅");
      db.update("insert into watch values(?,?,?,?,?,?)", c, j, z, w, day, start);
      return j;
    }
    checkState(supply.slot.remain > 0, "时段已满或暂停");
    int worker = supply.crew.getFirst();
    String finish = supply.slot.closing;
    quota(p, c, day, start, finish, 0);
    long fee = amount(zone, "fee"),
        total = fee + amount(project, "price"),
        pre =
            deposit(
                p, project, fee, worker, count("select exempt from account where id=?", c) == 1);
    checkState(total == number(d, "total", 0, 999999999), "金额已变化，请刷新");
    if (u.customer()) checkState(pre == number(d, "deposit", 0, 999999999), "定金已变化，请刷新");
    String choice = field(d, "preference", 120);
    checkState(Arrays.asList(s(project, "variants").split("/")).contains(choice), "选项已变更");
    checkState(n(project, "revision") == id(d, "version"), "套餐已变更，请重新选择");
    String phone = field(d, "phone", 16);
    if (!phone.matches("1[0-9]{10}")) throw new Problem("请填写 11 位手机号");
    String memo = optional(d, "memo", n(project, "charsmax"));
    if (n(project, "mandatory") == 1 && memo.isEmpty())
      throw new Problem("请填写" + project.get("question"));
    var t = now();
    var startAt = day.atTime(LocalTime.parse(start));
    String state = pre > 0 ? "待支付" : n(p, "approval") == 1 ? "待确认" : "待接单";
    db.update(
        "insert into booking(customer,worker,project,zoneid,day,opening,closing,title,area,price,fee,total,deposit,contact,phone,stage,shots,preference,question,memo,state,code,actor,approval,cancelmin,refund,fixedback,created,updated,expires) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        c,
        worker,
        j,
        z,
        day,
        start,
        finish,
        project.get("title"),
        zone.get("area"),
        project.get("price"),
        fee,
        total,
        pre,
        field(d, "contact", 24),
        phone,
        project.get("stage"),
        project.get("shots"),
        project.get("prompt") + " · " + choice,
        project.get("question"),
        memo,
        state,
        UUID.randomUUID().toString().replace("-", "").substring(0, 16),
        u.id(),
        p.get("approval"),
        p.get("cancelmin"),
        p.get("refund"),
        p.get("fixedback"),
        t,
        t,
        t.plusMinutes(n(p, "minutes")).isBefore(startAt)
            ? t.plusMinutes(n(p, "minutes"))
            : startAt);
    int i = last();
    notifyOrder(i, state);
    return i;
  }

  void notifyOrder(int i, String event) {
    var r = one("select * from booking where id=?", i);
    String text =
        "#"
            + i
            + " "
            + r.get("title")
            + " · "
            + r.get("day")
            + " "
            + r.get("opening")
            + " · "
            + event;
    tell(n(r, "customer"), text);
    tell(0, text);
    if (!Set.of("待确认", "待支付", "已超时").contains(s(r, "state"))) tell(n(r, "worker"), text);
  }

  void post(
      int customer,
      int actor,
      Integer booking,
      String op,
      long delta,
      int points,
      int passes,
      long cash,
      String memo) {
    var a = one("select * from account where id=?", customer);
    long balance = check(amount(a, "balance") + delta, "储值");
    check(amount(a, "points") + points, "积分");
    check(amount(a, "passes") + passes, "次卡");
    db.update(
        "update account set balance=?,points=points+?,passes=passes+? where id=?",
        balance,
        points,
        passes,
        customer);
    db.update(
        "insert into ledger(customer,actor,booking,operation,delta,balance,points,passes,cash,created,memo) values(?,?,?,?,?,?,?,?,?,?,?)",
        customer,
        actor,
        booking,
        op,
        delta,
        balance,
        points,
        passes,
        cash,
        now(),
        memo);
  }

  static long back(long paid, int rate, long fixed) {
    return Math.min(paid, fixed > 0 ? fixed : (paid * rate + 50) / 100);
  }

  void handle(User u, Map<String, String> d, Map<String, Object> p, String op, int i) {
    var b = one("select * from booking where id=?", i);
    int w = n(b, "worker"), c = n(b, "customer"), j = n(b, "project"), z = n(b, "zoneid");
    boolean owner = u.customer() && u.id() == c, tech = u.kind().equals("tech") && u.id() == w;
    u.require(owner || tech || u.admin());
    revision(b, d);
    var t = now();
    var day = date(s(b, "day"));
    var start = day.atTime(LocalTime.parse(s(b, "opening")));
    String state = s(b, "state"), next = state;
    boolean movable = Set.of("待支付", "待确认", "待接单", "已接单").contains(state);
    long pre = amount(b, "deposit"), paid = amount(b, "paid");
    switch (op) {
      case "支付" -> {
        u.require(owner);
        checkState(
            state.equals("待支付")
                && t.isBefore(LocalDateTime.parse(s(b, "expires").replace(' ', 'T'))),
            "支付已截止");
        quota(p, c, day, s(b, "opening"), s(b, "closing"), i);
        int pts = number(d, "points", 0, 999999999), pass = flag(d, "usedpass");
        if (pass > 0)
          checkState(
              count(
                      "select count(*) from account where id=? and scopeid in(0,?) and shop in(0,?)",
                      c,
                      j,
                      z)
                  > 0,
              "次卡不适用");
        checkState(pts <= pre && (pass == 0 || pts == 0), "积分超额或重复抵扣");
        post(c, u.id(), i, "定金", pass == 1 ? 0 : pts - pre, -pts, -pass, 0, "内部扣付");
        db.update(
            "update booking set paid=?,usedpoints=?,usedpass=? where id=?", pre, pts, pass, i);
        next = n(b, "approval") == 1 ? "待确认" : "待接单";
      }
      case "确认预约" -> {
        u.require(u.admin());
        checkState(state.equals("待确认"), "无需确认");
        next = "待接单";
      }
      case "改派", "改约" -> {
        boolean change = op.equals("改派");
        u.require(u.admin() || owner && !change);
        checkState(
            movable && (u.admin() || t.isBefore(start.minusMinutes(n(b, "cancelmin")))), "不可改动");
        var newDay = change ? day : date(d.get("day"));
        String begin = change ? s(b, "opening") : clock(d, "opening");
        int worker = change ? id(d, "worker") : w;
        checkState(
            change ? worker != w : !day.equals(newDay) || !begin.equals(b.get("opening")),
            "请选择不同的摄影师或时段");
        var a = slot(p, one("select * from service where id=?", j), z, worker, newDay, begin, i);
        checkState(a.slot.remain > 0, "档期冲突");
        quota(p, c, newDay, begin, a.slot.closing, i);
        db.update(
            "update booking set worker=?,day=?,opening=?,closing=?,reminded=0,expires=least(expires,?) where id=?",
            worker,
            newDay,
            begin,
            a.slot.closing,
            newDay.atTime(LocalTime.parse(begin)),
            i);
        if (state.equals("已接单")) next = "待接单";
        if (change) tell(w, "预约单 #" + i + " 已改派");
      }
      case "取消预约" -> {
        u.require(owner || u.admin());
        checkState(
            movable && (u.admin() || t.isBefore(start.minusMinutes(n(b, "cancelmin")))),
            "不可取消，请联系前台");
        if (paid > 0) {
          int pass = n(b, "usedpass"), pts = n(b, "usedpoints");
          long refund =
              u.admin() || pass > 0 ? paid : back(paid, n(b, "refund"), amount(b, "fixedback"));
          long credit = pass > 0 ? 0 : Math.min(paid - pts, refund);
          post(c, u.id(), i, "退款", credit, pass > 0 ? 0 : (int) (refund - credit), pass, 0, "取消预约");
          db.update("update booking set returned=? where id=?", refund, i);
        }
        next = "已取消";
      }
      case "接单" -> {
        u.require(tech);
        checkState(state.equals("待接单"), "不能接单");
        next = "已接单";
      }
      case "到店核销" -> {
        u.require(tech || u.admin());
        checkState(
            Set.of("待接单", "已接单").contains(state)
                && day.equals(t.toLocalDate())
                && s(b, "code").equals(field(d, "code", 32)),
            "请核对当日预约及核销码");
        next = "已到店";
      }
      case "爽约" -> {
        u.require(tech || u.admin());
        checkState(!start.isAfter(t) && Set.of("待接单", "已接单").contains(state), "未到预约时间或已核销");
        next = "爽约";
        if (n(p, "penalty") > 0
            && count("select count(*) from booking where customer=? and state='爽约'", c) + 1
                >= n(p, "penalty"))
          db.update("update account set blocked=1,revision=revision+1 where id=?", c);
      }
      case "完成结算" -> {
        u.require(tech || u.admin());
        checkState(state.equals("已到店"), "请先核销");
        long cash = amount(b, "total") - paid;
        checkState(price(d, "cash") == cash, "实收尾款不符");
        post(c, u.id(), i, "尾款", 0, 0, 0, cash, "现场收款");
        next = "已完成";
      }
      case "评价" -> {
        u.require(owner);
        checkState(state.equals("已完成"), "完成后可评价");
        db.update(
            "insert into feedback(booking,stars,skill,commentary,liked,created)values(?,?,?,?,?,?)",
            i,
            number(d, "stars", 1, 5),
            number(d, "skill", 1, 5),
            field(d, "commentary", 200),
            flag(d, "liked"),
            t);
      }
      default -> throw new Problem("未知操作");
    }
    db.update("update booking set state=?,updated=?,revision=revision+1 where id=?", next, t, i);
    notifyOrder(i, op + " · " + next);
    if (Set.of("改约", "改派", "取消预约", "爽约").contains(op)) wake();
  }

  @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 15000)
  @Transactional
  public void tick() {
    lock();
    var t = now();
    var ids =
        db.queryForList(
            "select id from booking where state='待支付' and expires<=?", Integer.class, t);
    for (int i : ids) {
      db.update("update booking set state='已超时',revision=revision+1,updated=? where id=?", t, i);
      notifyOrder(i, "支付超时，已释放");
      audit("系统", "超时取消", "ID " + i, "成功");
    }
    if (!ids.isEmpty()) wake();
    for (int i :
        db.queryForList(
            "select id from booking where day=? and reminded=0 and state in ('待接单','已接单')",
            Integer.class,
            t.toLocalDate().plusDays(1))) {
      notifyOrder(i, "明日到店");
      db.update("update booking set reminded=1 where id=?", i);
    }
  }
}
