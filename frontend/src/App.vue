<script setup>
import { ref, computed, nextTick, onMounted } from "vue";
import jsQR from "jsqr";
import QRCode from "qrcode";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import {
  titles,
  columns,
  labels,
  money,
  yuan,
  number,
  filters,
  name,
  show,
  fields,
  choices,
  types,
} from "./model";
import { download } from "./excel";
const self = location.pathname != "/admin.html",
  user = ref(),
  loading = ref(true),
  busy = ref(false),
  error = ref(""),
  issue = ref(""),
  message = ref(""),
  mobile = ref(false);
const creds = ref({ login: "", password: "" }),
  kind = ref(self ? "menu" : "orders"),
  date = ref(""),
  today = ref(""),
  menu = ref(),
  data = ref(),
  page = ref(1),
  draft = ref({}),
  query = ref({}),
  detail = ref(),
  dialog = ref(),
  form = ref({}),
  op = ref(""),
  target = ref({}),
  qr = ref();
const admin = computed(() => user.value?.kind === "admin");
const nav = computed(() =>
  admin.value
    ? [
        "orders",
        "menu",
        "services",
        "gallery",
        "segments",
        "zones",
        "shifts",
        "pauses",
        "accounts",
        "policy",
        "ledger",
        "reviews",
        "stats",
        "rank",
        "notices",
        "audit",
      ]
    : self
      ? ["menu", "orders", "ledger", "reviews", "notices"]
      : ["orders", "shifts", "notices", "reviews"],
);
const title = computed(() =>
  kind.value === "menu" && !self ? "代客预约" : titles[kind.value],
);
const cols = computed(() =>
  kind.value === "stats" && query.value.period === "时段"
    ? ["title", "technician", "opening", "orders", "done", "missed", "revenue"]
    : columns[kind.value]?.split(" ") || [],
);
const hasDay = computed(() =>
  [
    "orders",
    "pauses",
    "stats",
    "rank",
    "ledger",
    "reviews",
    "audit",
    "notices",
  ].includes(kind.value),
);
const fieldList = computed(() => [
  ...(!self && op.value === "预约" ? ["login"] : []),
  ...(fields[op.value]?.split(" ") || []),
  ...(op.value === "修改档案" && target.value.kind === "tech"
    ? ["workdays", "daymax", "parallelmax"]
    : []),
]);
const editable = computed(() =>
  admin.value
    ? {
        services: "保存项目",
        segments: "保存时段",
        gallery: "保存样片",
        zones: "保存门店",
        shifts: "保存排班",
        policy: "保存规则",
        accounts: "修改档案",
      }[kind.value]
    : null,
);
const additions = {
  services: "新增项目",
  segments: "新增时段",
  gallery: "新增样片",
  zones: "新增门店",
  shifts: "新增排班",
  accounts: "新增账号",
  pauses: "临时停约",
};
const pick = ref({ worker: 0 }),
  selected = ref("");
const current = computed(() =>
  menu.value?.services.find((j) => j.id === pick.value.project),
);
const zone = computed(() =>
  menu.value?.zones.find((z) => z.id === pick.value.zoneid),
);
const slot = computed(() =>
  menu.value?.slots?.find((v) => v.opening === selected.value),
);
function switchTeam() {
  pick.value.worker = 0;
  load();
}
function dayPlus(day, n) {
  let x = new Date(day + "T00:00:00Z");
  x.setUTCDate(x.getUTCDate() + n);
  return x.toISOString().slice(0, 10);
}
function options(k) {
  const values = {
    worker: menu.value?.staff,
    project: menu.value?.services,
    scopeid: menu.value?.services,
    zoneid: menu.value?.zones,
    shop: menu.value?.zones,
    preference: undefined,
  }[k];
  if (k === "preference")
    return Object.fromEntries(
      current.value.variants.split("/").map((x) => [x, x]),
    );
  if (!values) return choices[k];
  return Object.fromEntries([
    ...(op.value === "临时停约" || ["scopeid", "shop"].includes(k)
      ? [[0, "全部"]]
      : []),
    ...values.map((a) => [a.id, a.title || a.label || a.area]),
  ]);
}
let epoch = 0;
function signout() {
  epoch++;
  user.value = null;
  loading.value = false;
  dialog.value?.close();
  detail.value = null;
  form.value = {};
  data.value = null;
  menu.value = null;
  pick.value = { worker: 0 };
  target.value = {};
  draft.value = {};
  query.value = {};
  mobile.value = false;
  message.value = "";
  error.value = "";
  issue.value = "";
  op.value = "";
  creds.value = { login: "", password: "" };
}
async function api(path, body) {
  const version = epoch;
  const r = await fetch("/api/" + path, {
    method: body ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-PhotoDesk": "1",
      ...(user.value ? { "X-Account": user.value.login } : {}),
    },
    body: body ? JSON.stringify(body) : null,
  }).catch(() => {
    throw Error(body ? "未收到结果，请先核对记录" : "网络不可用");
  });
  const x = await r.json().catch(() => ({}));
  if (version !== epoch) throw Error("请求已过期");
  if (!r.ok) {
    if (r.status === 401 && user.value) signout();
    throw Error(
      x.message ||
        (r.status === 429 ? "请求频繁，请稍后重试" : "请求失败 " + r.status),
    );
  }
  return x;
}
async function session(login = false) {
  busy.value = true;
  error.value = "";
  try {
    if (login)
      await api("login", { ...creds.value, mode: self ? "customer" : "staff" });
    const x = await api("session");
    if ((x.user.kind === "customer") !== self) throw Error("请切换登录入口");
    user.value = x.user;
    today.value = x.today;
    date.value = x.today;
    creds.value.password = "";
    await go(nav.value[0]);
  } catch (e) {
    if (login || e.message !== "请重新登录") error.value = e.message;
  } finally {
    busy.value = false;
    loading.value = false;
  }
}
onMounted(() => session());
async function logout() {
  try {
    await api("logout", {});
    signout();
  } catch (e) {
    error.value = e.message;
  }
}
function go(k) {
  kind.value = k;
  detail.value = null;
  mobile.value = false;
  message.value = "";
  window.scrollTo(0, 0);
  return reset();
}
function reset() {
  draft.value = ["stats", "rank"].includes(kind.value)
    ? { period: "月", day: today.value }
    : {};
  return search();
}
function search() {
  query.value = Object.fromEntries(
    Object.entries(draft.value).filter(([, v]) => v != null),
  );
  return load(1);
}
function url() {
  return (
    "page?" +
    new URLSearchParams({ ...query.value, kind: kind.value, page: page.value })
  );
}
async function load(pg = page.value) {
  const version = ++epoch;
  loading.value = true;
  error.value = "";
  page.value = pg;
  try {
    if (kind.value === "menu") {
      const x = await api(
        "menu?" + new URLSearchParams({ ...pick.value, day: date.value }),
      );
      menu.value = x;
      today.value = x.today;
      pick.value.project = x.project;
      pick.value.zoneid = x.zoneid;
      selected.value =
        x.slots?.find((s) => s.remain)?.opening ||
        x.slots?.find((s) => s.state === "已满")?.opening;
    } else {
      if (
        admin.value &&
        [
          "orders",
          "gallery",
          "segments",
          "accounts",
          "shifts",
          "pauses",
        ].includes(kind.value)
      )
        menu.value = await api("menu?day=" + today.value);
      const x = await api(url());
      data.value = x;
      page.value = x.page;
    }
  } catch (e) {
    if (version === epoch) error.value = e.message;
  } finally {
    if (version === epoch) loading.value = false;
  }
}
async function exportFile() {
  busy.value = true;
  try {
    download(kind.value, title.value, await api(url() + "&export=true"));
  } catch (e) {
    message.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function view(row) {
  detail.value = row;
  await nextTick();
  if (row.code && qr.value)
    await QRCode.toCanvas(qr.value, row.code, { width: 196, margin: 3 });
}
function actions(r) {
  if (kind.value === "orders") {
    let a = [],
      st = r.state;
    if (self && st === "待支付") a.push("支付");
    if (admin.value && st === "待确认") a.push("确认预约");
    if (
      (self || admin.value) &&
      ["待支付", "待确认", "待接单", "已接单"].includes(st)
    )
      a.push(...(admin.value ? ["改派"] : []), "改约", "取消预约");
    if (!self) {
      if (!admin.value && st === "待接单") a.unshift("接单");
      if (["已接单", "待接单"].includes(st)) a.push("到店核销", "爽约");
      if (st === "已到店") a.push("完成结算");
    }
    if (self && st === "已完成" && !r.reviewed) a.push("评价");
    return a;
  }
  if (kind.value === "accounts")
    return ["修改档案", ...(r.kind === "customer" ? ["入账"] : []), "重置密码"];
  if (kind.value === "pauses") return ["恢复时段"];
  if (kind.value === "reviews" && admin.value) return ["回复", "删除点评"];

  return editable.value ? [editable.value] : [];
}
function edit(action, r = {}) {
  issue.value = "";
  op.value = action;
  target.value = r;
  const defaults = {
    category: "静物摄影",
    stage: "拍摄",
    shots: 6,
    daycap: 20,
    prompt: "布景",
    variants: "纯色/场景",
    weekdays: "1234567",
    opening: "08:00",
    closing: "18:00",
    duration: 60,
    capacity: 2,
    weekend: 1,
    question: "拍摄需求",
    mandatory: 1,
    charsmax: 80,
    enabled: 1,
    deposit: "0",
    kind: "customer",
    worker: 0,
    project: 0,
    day: today.value,
    points: 0,
    passes: 0,
    amount: 0,
    scopeid: 0,
    shop: 0,
    purpose: "作品",
    usedpass: 0,
    stars: 5,
    skill: 5,
    liked: 1,
    cash: yuan(r.tail).slice(1),
  };
  const d = { op: action };
  for (const key of fieldList.value)
    d[key] =
      r[key] != null
        ? money.includes(key)
          ? (r[key] / 100).toFixed(2)
          : r[key]
        : (defaults[key] ?? "");
  if (r.id) d.id = r.id;
  if (r.revision) d.revision = r.revision;
  if (action === "改派") d.worker = "";
  if (action === "入账") Object.assign(d, { points: 0, passes: 0, amount: 0 });
  if (action === "预约" || action === "入账") d.token = crypto.randomUUID();
  if (["预约", "订阅", "退订"].includes(action))
    Object.assign(d, pick.value, {
      day: date.value,
      opening: slot.value.opening,
      total: menu.value.total,
      deposit: slot.value.deposit,
      version: current.value.revision,
    });
  dialog.value
    .querySelectorAll("input[type=file]")
    .forEach((input) => (input.value = ""));
  form.value = d;
  dialog.value.showModal();
}
async function submit() {
  if (busy.value) return;
  busy.value = true;
  issue.value = "";
  try {
    const result = await api("command", form.value);
    dialog.value.close();
    detail.value = null;
    form.value = {};
    if (op.value === "改密") {
      signout();
      return;
    }
    if (op.value === "预约") await go("orders");
    else await load();
    message.value = op.value + "成功 · #" + result.id;
  } catch (e) {
    if (user.value) issue.value = e.message;
    else error.value = e.message;
  } finally {
    busy.value = false;
  }
}
const description = computed(() => {
  const r = target.value;
  if (["预约", "订阅", "退订"].includes(op.value))
    return (
      current.value.title +
      " · " +
      zone.value.area +
      " · " +
      date.value +
      " " +
      slot.value.opening +
      " · 合计 " +
      yuan(menu.value.total)
    );
  return (
    {
      支付: "应付定金 " + yuan(r.deposit) + "，100 积分抵 1 元。次卡抵整笔定金",
      完成结算: "请核对现场实收 " + yuan(r.tail) + "",
      取消预约:
        "取消后释放档期，预计退还 " +
        (r.usedpass
          ? "1 次"
          : yuan(
              admin.value
                ? r.paid
                : Math.min(
                    r.paid,
                    r.fixedback || Math.floor((r.paid * r.refund + 50) / 100),
                  ),
            )),
      爽约: "登记后结束预约单，保留定金",
      改约: "保留摄影师及原价，重新校验档期",
      删除点评: "删除后不再展示该条评价",
      临时停约: "保留原有预约",
      修改档案: "保存后该账号需重新登录",
    }[op.value] || ""
  );
});
async function attach(event, scan) {
  let file = event.target.files[0];
  if (!file) return;
  let draft = form.value;
  issue.value = "";
  busy.value = true;
  try {
    if (scan) {
      if (file.size > 8000000) throw Error("凭证文件过大");
      const img = await createImageBitmap(file);
      const c = document.createElement("canvas");
      let ratio = Math.min(1, 1280 / Math.max(img.width, img.height));
      c.width = img.width * ratio;
      c.height = img.height * ratio;
      let ctx = c.getContext("2d");
      ctx.drawImage(img, 0, 0, c.width, c.height);
      img.close();
      let code = jsQR(
        ctx.getImageData(0, 0, c.width, c.height).data,
        c.width,
        c.height,
      )?.data;
      if (!/^[a-f0-9]{16}$/.test(code || ""))
        throw Error("未识别核销码，请重新拍照或输入");
      draft.code = code;
    } else {
      delete draft.picture;
      if (file.size > 1000000 || file.type !== "image/jpeg")
        throw Error("请选择 1 MB 以内 JPEG");
      draft.picture = await new Promise((resolve, reject) => {
        let reader = new FileReader();
        reader.onload = () => resolve(reader.result.split(",")[1]);
        reader.onerror = () => reject(Error("文件读取失败"));
        reader.readAsDataURL(file);
      });
    }
  } catch (e) {
    issue.value = e.message;
    event.target.value = "";
  } finally {
    busy.value = false;
  }
}
const photos = computed(() =>
  [...(menu.value?.gallery || [])].sort(
    (a, b) =>
      Number(b.purpose === "广告封面") - Number(a.purpose === "广告封面"),
  ),
);
function caption(k) {
  if (k === "preference") return current.value.prompt;

  return k === "memo" && op.value === "预约" ? current.value.question : name(k);
}
function printReceipt() {
  window.print();
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      @click="mobile = !mobile"
    >
      <i class="next-icon next-icon-menu next-medium"></i></button
    ><a href="https://www.zhuatech.cn/" class="brand"
      >知华科技<span>摄影预约</span></a
    >
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" @click="edit('改密')">改密</button
      ><button class="link" @click="logout">退出</button></template
    >
  </header>
  <main v-if="!user" class="login-page">
    <form v-if="!loading" class="login-content" @submit.prevent="session(true)">
      <h1>{{ self ? "摄影预约" : "影楼管理" }}</h1>
      <label
        >账号<input v-model.trim="creds.login" autocomplete="username" required
      /></label>
      <label
        >密码<input
          v-model="creds.password"
          type="password"
          autocomplete="current-password"
          required
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button
      ><a :href="self ? '/admin.html' : '/'">{{
        self ? "影楼管理入口" : "摄影预约入口"
      }}</a>
    </form>
  </main>
  <template v-else>
    <div v-if="mobile" class="shade" @click="mobile = false"></div>
    <nav :class="['sidebar', { open: mobile }]">
      <h2>{{ self ? "客户预约" : "影楼管理" }}</h2>
      <button
        v-for="k in nav"
        :key="k"
        :class="{ active: kind === k }"
        :disabled="busy"
        @click="go(k)"
      >
        {{ k === "menu" && !self ? "代客预约" : titles[k] }}
      </button>
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go(nav[0])">工作台</button> / {{ title }}
      </div>
      <div class="heading" :class="{ bookingTitle: kind === 'menu' }">
        <h1>{{ title }}</h1>
        <div class="row-actions">
          <button
            v-if="admin && additions[kind]"
            class="primary"
            @click="
              edit(
                ['accounts', 'pauses'].includes(kind)
                  ? additions[kind]
                  : editable,
              )
            "
          >
            {{ additions[kind] }}
          </button>
          <button
            v-if="kind === 'orders' && (self || admin)"
            class="primary"
            @click="go('menu')"
          >
            {{ self ? "摄影预约" : "代客预约" }}</button
          ><button v-if="kind === 'menu'" @click="load()">刷新余量</button>
        </div>
      </div>
      <p v-if="message" role="status">{{ message }}</p>
      <div v-if="loading" class="empty">正在加载…</div>
      <div v-else-if="error" role="alert">
        {{ error }} <button @click="load()">重试</button>
      </div>
      <section v-else-if="kind === 'menu' && menu" class="order">
        <template v-if="current && zone">
          <div class="samples" v-if="photos.length">
            <figure
              v-for="pic in photos.filter((x) => x.purpose !== '须知封面')"
              :key="pic.id"
            >
              <a :href="'/api/image/' + pic.id" target="_blank" rel="noopener"
                ><img :src="'/api/image/' + pic.id" :alt="pic.caption"
              /></a>
              <figcaption>{{ pic.caption }}</figcaption>
            </figure>
          </div>
          <div class="selectors">
            <label
              >项目套餐<select v-model="pick.project" @change="switchTeam">
                <option v-for="j in menu.services" :key="j.id" :value="j.id">
                  {{ j.stage }} · {{ j.category }} · {{ j.title }}
                </option>
              </select></label
            >
            <label
              >门店<select v-model="pick.zoneid" @change="switchTeam">
                <option v-for="z in menu.zones" :key="z.id" :value="z.id">
                  {{ z.area }}
                </option>
              </select></label
            >
            <label
              >摄影师<select v-model="pick.worker" @change="load()">
                <option :value="0">自动分配</option>
                <option v-for="a in menu.team" :key="a.id" :value="a.id">
                  {{ a.label }}
                </option>
              </select></label
            >
          </div>
          <div class="quote">
            <span
              >{{ current.stage }} {{ current.shots }} 张 · 套餐
              {{ yuan(current.price) }}
              <template v-if="zone.fee"
                >＋ 场地费 {{ yuan(zone.fee) }}</template
              ></span
            ><span class="spacer"></span
            ><strong v-if="zone.fee">{{ yuan(menu.total) }}</strong>
          </div>
          <div class="conditions">
            <img
              class="terms-cover"
              v-for="pic in photos.filter((x) => x.purpose === '须知封面')"
              :key="pic.id"
              :src="'/api/image/' + pic.id"
              :alt="pic.caption"
            />
            <p class="terms">{{ current.instructions }}</p>
          </div>
          <div class="bar">
            <label
              >预约日期
              <input
                v-model="date"
                type="date"
                :min="today"
                :max="dayPlus(today, menu.days)"
                @change="load()" /></label
            ><span class="spacer"></span
            ><span v-if="self"
              >储值 {{ yuan(menu.wallet.balance) }} · 次卡
              {{ menu.wallet.passes }} 次 · {{ menu.wallet.points }} 积分</span
            >
          </div>
          <div class="dates">
            <button
              v-for="n in Math.min(menu.days + 1, 7)"
              :key="n"
              :class="{ chosen: date === dayPlus(today, n - 1) }"
              @click="
                date = dayPlus(today, n - 1);
                load();
              "
            >
              {{
                n === 1
                  ? "今天"
                  : "周" +
                    "日一二三四五六"[
                      new Date(dayPlus(today, n - 1)).getUTCDay()
                    ]
              }}<strong>{{ dayPlus(today, n - 1).slice(5) }}</strong>
            </button>
          </div>
          <div v-if="menu.slots.length" class="slots">
            <button
              v-for="v in menu.slots"
              :key="v.opening"
              :disabled="!v.remain && (!self || v.state === '停约')"
              :class="{ chosen: selected === v.opening }"
              @click="selected = v.opening"
            >
              <strong>{{ v.opening }}–{{ v.closing }}</strong
              >{{
                v.remain
                  ? "可约 " + v.remain + " 位"
                  : v.watching
                    ? "已订阅"
                    : v.state
              }}
            </button>
          </div>
          <p v-else class="empty">暂无可约时段，请更换日期或摄影师</p>
          <div v-if="slot" class="quote checkout">
            <span
              >{{ slot.opening }} ·
              {{
                slot.remain
                  ? self
                    ? "定金 " + yuan(slot.deposit)
                    : "客户本人支付"
                  : "已满"
              }}</span
            ><span class="spacer"></span>
            <button v-if="slot.remain" class="primary" @click="edit('预约')">
              填写预约信息
            </button>
            <button
              v-else-if="self && slot.state === '已满'"
              @click="edit(slot.watching ? '退订' : '订阅')"
            >
              {{ slot.watching ? "取消订阅" : "订阅空位" }}
            </button>
          </div>
        </template>
        <p v-else class="empty">暂无开放的项目或门店</p>
      </section>
      <section v-else-if="data" class="results">
        <form v-if="kind !== 'policy'" class="filters" @submit.prevent="search">
          <input
            v-model.trim="draft.q"
            aria-label="关键词"
            :placeholder="
              kind === 'orders' ? '项目、单号、门店或摄影师' : '关键词'
            "
          />
          <select v-if="filters[kind]" v-model="draft.state" aria-label="状态">
            <option :value="undefined">全部状态</option>
            <option v-for="st in filters[kind]" :key="st">{{ st }}</option>
          </select>
          <input
            v-if="hasDay"
            v-model="draft.day"
            aria-label="日期"
            type="date"
          />
          <template v-if="['rank', 'stats'].includes(kind)"
            ><select v-model="draft.period" aria-label="周期">
              <option
                v-for="x in kind === 'rank'
                  ? ['年', '月', '日']
                  : ['年', '月', '日', '时段']"
                :key="x"
                :value="x"
              >
                按{{ x }}
              </option></select
            ><input
              v-if="kind === 'rank'"
              v-model="draft.max"
              type="number"
              min="0"
              placeholder="最多预约次数"
          /></template>
          <button class="primary">查询</button
          ><button type="button" @click="reset">重置</button>
          <button
            v-if="admin && ['orders', 'ledger', 'stats', 'rank'].includes(kind)"
            type="button"
            class="setup"
            :disabled="busy"
            @click="exportFile"
          >
            导出 Excel
          </button>
        </form>
        <div v-if="kind === 'ledger'" class="metrics">
          <div v-for="k in ['net', 'cash', 'points', 'passes']" :key="k">
            {{ k === "net" ? "储值净变动" : name(k)
            }}<strong>{{
              ["net", "cash"].includes(k)
                ? yuan(data.summary[k])
                : data.summary[k] || 0
            }}</strong>
          </div>
        </div>
        <div v-if="!data.rows.length" class="empty">
          暂无记录 <button class="link" @click="reset">重置条件</button>
        </div>
        <template v-else>
          <div class="desktop-record-table">
            <table>
              <thead>
                <tr>
                  <th v-for="k in cols" :key="k" :class="{ number: number(k) }">
                    {{ name(k, kind) }}
                  </th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="r in data.rows" :key="r.id">
                  <td
                    v-for="(k, j) in cols"
                    :key="k"
                    :class="{ number: number(k) }"
                  >
                    <template v-if="!j"
                      ><button class="link name" @click="view(r)">
                        {{ show(r, k) }}</button
                      ><span
                        v-if="
                          r.login || kind === 'orders' || kind === 'services'
                        "
                        class="code-line"
                        >{{ r.label || r.login }}
                        {{
                          ["orders", "services"].includes(kind)
                            ? " #" + r.id
                            : ""
                        }}</span
                      ></template
                    >
                    <StatusText
                      v-else-if="k === 'state'"
                      :text="r.state"
                    /><template v-else>{{ show(r, k) }}</template>
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link" @click="view(r)">详情</button
                      ><button
                        v-for="a in actions(r).slice(
                          0,
                          kind === 'accounts' ? 2 : 1,
                        )"
                        :key="a"
                        class="link"
                        @click="edit(a, r)"
                      >
                        {{ a === editable ? "编辑" : a }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="mobile-record-list">
            <article v-for="r in data.rows" :key="r.id">
              <div class="mobile-record-heading">
                <button class="link name" @click="view(r)">
                  {{ show(r, cols[0]) }}
                  {{ kind === "orders" ? r.label : r.login }}
                  {{ kind === "orders" ? "#" + r.id : "" }}</button
                ><StatusText v-if="r.state" :text="r.state" />
              </div>
              <p>
                {{
                  cols
                    .slice(1)
                    .filter((k) => k !== "state")
                    .map((k) =>
                      k === "weekdays"
                        ? "每周 " +
                          [...r.weekdays]
                            .map((d) => " 一二三四五六日"[Number(d)])
                            .join("、")
                        : k === "duration"
                          ? r.duration + " 分钟"
                          : (["area", "day", "title", "category"].includes(k)
                              ? ""
                              : name(k, kind) + " ") + show(r, k),
                    )
                    .join(" · ")
                }}
              </p>
              <div class="row-actions">
                <button class="link" @click="view(r)">详情</button
                ><button
                  v-for="a in actions(r).slice(0, 2)"
                  :key="a"
                  class="link"
                  @click="edit(a, r)"
                >
                  {{ a === editable ? "编辑" : a }}
                </button>
              </div>
            </article>
          </div>
        </template>
        <div class="pager">
          共 {{ data.summary.total }} 条<button
            :disabled="page <= 1"
            @click="load(page - 1)"
          >
            上一页</button
          >{{ page }} / {{ Math.max(1, Math.ceil(data.summary.total / 10))
          }}<button
            :disabled="page * 10 >= data.summary.total"
            @click="load(page + 1)"
          >
            下一页
          </button>
        </div>
      </section>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer
      v-if="detail"
      :title="title + ' · ' + show(detail, cols[0])"
      @close="detail = null"
    >
      <div class="detail-context">
        #{{ detail.id }} {{ detail.login
        }}<StatusText v-if="detail.state" :text="detail.state" />
      </div>
      <img
        v-if="kind === 'gallery'"
        class="preview"
        :src="'/api/image/' + detail.id"
        :alt="detail.caption"
      />
      <div v-if="detail.code" class="ticket">
        <canvas ref="qr"></canvas><strong>{{ detail.code }}</strong>
        <p>
          {{ detail.day }} · {{ detail.area }} · {{ detail.opening }}–{{
            detail.closing
          }}
        </p>
      </div>
      <div class="action-bar">
        <button
          v-if="
            kind === 'orders' &&
            ['已接单', '待接单', '已到店', '已完成'].includes(detail.state)
          "
          @click="printReceipt"
        >
          打印凭证
        </button>
        <button v-for="a in actions(detail)" :key="a" @click="edit(a, detail)">
          {{ a }}
        </button>
      </div>
      <div class="details-grid">
        <template
          v-for="k in Object.keys(detail).filter(
            (k) =>
              labels[k] &&
              !(
                kind === 'accounts' &&
                (detail.kind === 'customer'
                  ? ['daymax', 'parallelmax', 'workdays']
                  : ['exempt', 'scopeid', 'shop', 'points', 'passes', 'balance']
                ).includes(k)
              ) &&
              !(
                kind === 'orders' &&
                ['worker', 'opening', 'closing'].includes(k)
              ) &&
              !(
                kind === 'shifts' && ['worker', 'zoneid', 'project'].includes(k)
              ) &&
              !['code', 'id', 'revision', 'state', 'enabled'].includes(k),
          )"
          :key="k"
          ><div>{{ name(k, kind) }}</div>
          <div>{{ show(detail, k) }}</div></template
        >
      </div>
    </RecordDrawer>
    <dialog
      ref="dialog"
      class="editor"
      @cancel="busy && $event.preventDefault()"
    >
      <form @submit.prevent="submit">
        <h2>
          {{ op }} {{ target.label || target.title || "" }}
          {{ target.id ? "#" + target.id : "" }}
        </h2>
        <div class="editor-body">
          <p v-if="description" class="context">{{ description }}</p>
          <label v-if="op === '保存样片' && !target.id"
            ><span>JPEG · 1 MB 内</span
            ><input
              required
              type="file"
              accept="image/jpeg"
              @change="attach($event, false)"
          /></label>
          <label v-if="op === '到店核销'"
            ><span>拍照识码</span
            ><input
              type="file"
              accept="image/*"
              capture="environment"
              @change="attach($event, true)"
          /></label>
          <label v-for="k in fieldList" :key="k"
            ><span>{{ caption(k) }}</span>
            <select v-if="options(k)" v-model="form[k]" required>
              <option v-for="(v, val) in options(k)" :key="val" :value="val">
                {{ v }}
              </option>
            </select>
            <input
              v-else
              v-model="form[k]"
              :type="types(k)"
              :minlength="types(k) === 'password' ? 10 : undefined"
              :required="k !== 'memo' || op !== '预约' || !!current.mandatory"
              :maxlength="
                types(k) === 'password'
                  ? 72
                  : k === 'memo' && op === '预约'
                    ? current.charsmax
                    : 200
              "
              :placeholder="types(k) === 'password' ? '至少 10 个字符' : ''"
          /></label>
          <p v-if="issue" role="alert">{{ issue }}</p>
        </div>
        <div class="bar">
          <button type="button" :disabled="busy" @click="dialog.close()">
            返回</button
          ><button class="primary" :disabled="busy">确认提交</button>
        </div>
      </form>
    </dialog>
  </template>
</template>
