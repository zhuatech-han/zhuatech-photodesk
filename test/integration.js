import { client, checks, empPass, secret } from "./client.js";
import assert from "node:assert/strict";
import { setTimeout as wait } from "node:timers/promises";
import { execFileSync } from "node:child_process";
const file = process.env.PHOTO_ENV;
assert.equal(file, ".env.qa", "isolated empty QA only");
const sql = (q) =>
  execFileSync(
    "docker",
    [
      "compose",
      "--env-file",
      file,
      "exec",
      "-T",
      "mysql",
      "sh",
      "-ec",
      'export MYSQL_PWD="$MYSQL_PASSWORD"; mysql -N -B -uphotodesk zhuatech_photodesk',
    ],
    { input: q, encoding: "utf8" },
  ).trim();
const admin = client(),
  one = client(),
  two = client(),
  tech = client(),
  other = client();
await admin.call("session", null, 401);
await admin.login();
const today = (await admin.call("session")).today;
const date = (n) =>
  new Date(Date.parse(today) + n * 86400000).toISOString().slice(0, 10);
assert.equal(
  (await admin.list("accounts")).summary.total,
  0,
  "use an empty test volume",
);
let seq = 0;
async function cmd(c, op, d, expected = 200) {
  if (++seq % 10 === 0) await wait(1050);
  return c.cmd(op, d, expected);
}
const run = (...args) => cmd(admin, ...args);
const many = async (n, fn) => {
  await wait(950);
  return Promise.all(Array.from({ length: n }, (_, i) => fn(i)));
};
const race = async (label, n, fn) => {
  let results = await many(n, fn);
  assert.equal(results.filter((x) => x.http === 200).length, 1);
  console.log(
    label,
    results.map((x) => x.http),
  );
  return results.findIndex((x) => x.http === 200);
};
const row = async (c, id) =>
  (await c.list("orders", { q: id })).rows.find((r) => r.id === id);
const ref = async (c, id) => ({ id, revision: (await row(c, id)).revision });
const act = async (c, op, id, data = {}, status) =>
  cmd(c, op, { ...(await ref(c, id)), ...data }, status);
let names = [
  "顾亦舟",
  "俞安",
  "许女士",
  "陈先生",
  "吴女士",
  "邵先生",
  "孙女士",
  "何女士",
  "夏先生",
  "董女士",
  "郑先生",
  "姚女士",
  "陆先生",
  "丁先生",
  "方女士",
  "杨先生",
];
for (let [i, label] of names.entries())
  await run("新增账号", {
    label,
    login: "photo" + i,
    kind: i < 2 ? "tech" : "customer",
    password: empPass,
    deposit: i === 0 ? 12 : 0,
  });
for (let [i, c] of [tech, other, one, two].entries())
  await c.login("photo" + i, empPass, i < 2 ? "staff" : "customer");
await one.call("command", { op: "预约" }, 403, false);
await one.list("audit", {}, 403);
await tech.list("accounts", {}, 403);
await tech.list("orders", { export: true }, 403);
await cmd(one, "保存规则", {}, 403);
import { projects } from "./fixtures.js";
import { readFileSync } from "node:fs";
await run("保存门店", { area: "南窗棚", fee: 0, enabled: 1 });
await run("保存门店", { area: "北岸棚", fee: 0, enabled: 1 });
for (let j of projects) await run("保存项目", j);
const pic = { project: 1, caption: "花枝与青釉", purpose: "作品", enabled: 1 };
await run("保存样片", { ...pic, picture: "bm90anBlZw==" }, 400);
await cmd(one, "保存样片", pic, 403);
for (let [i, caption] of [
  "花枝与青釉",
  "光下的陶瓶",
  "暖调柑橘",
  "预约须知",
].entries())
  await run("保存样片", {
    ...pic,
    caption,
    purpose: i === 3 ? "须知封面" : i === 0 ? "广告封面" : "作品",
    picture: readFileSync("test/still" + (i % 3) + ".jpg").toString("base64"),
  });
const shift = {
  worker: 2,
  project: 1,
  zoneid: 1,
  weekdays: "1234567",
  opening: "09:00",
  closing: "19:00",
  enabled: 1,
};
const seg = {
  project: 2,
  weekdays: shift.weekdays,
  capacity: 2,
  weekend: 1,
  opening: "09:00",
  closing: "10:15",
  enabled: 1,
};
await run("保存时段", seg);
await run("保存时段", { ...seg, opening: "09:30" }, 409);
await run("保存时段", {
  ...seg,
  opening: "10:15",
  closing: "11:30",
  capacity: 1,
});
await run("保存排班", { ...shift, project: 12 });
await run("保存排班", { ...shift, zoneid: 2 });
await run("保存排班", { ...shift, project: 2, worker: 3 });
await run("保存排班", shift);
await run("保存排班", { ...shift, opening: "09:00" }, 409);
await run("保存排班", { ...shift, worker: 3 });
await run("保存排班", { ...shift, project: 2 });
let entry = {
  id: 4,
  token: secret(),
  amount: 300,
  points: 500,
  passes: 3,
  scopeid: 1,
  shop: 1,
  memo: "线下入账",
};
await many(4, () => admin.cmd("入账", entry));
assert.equal((await one.list("ledger")).summary.total, 1);
await run("入账", { ...entry, amount: 50 }, 409);
await run("入账", { ...entry, id: 5, token: secret() });
const req = (extra = {}) => ({
  worker: 2,
  day: date(2),
  opening: "09:00",
  zoneid: 1,
  project: 1,
  deposit: 5000,
  version: 1,
  total: 30000,
  preference: "米白",
  contact: "样例客户",
  phone: "10000000000",
  memo: "陶器一组，保留釉色",
  token: secret(),
  ...extra,
});
const book = (c, d = {}, status) => cmd(c, "预约", req(d), status);
const menu = async (day, project = 2, worker = 0) =>
  one.call("menu?day=" + day + "&project=" + project + "&worker=" + worker);
const days = Array.from({ length: 7 }, (_, i) => date(i + 1));
const weekday = days.find((d) => ![0, 6].includes(new Date(d).getUTCDay()));
const weekend = days.find((d) => [0, 6].includes(new Date(d).getUTCDay()));
assert.deepEqual(
  (await menu(weekday)).slots.map((x) => x.remain),
  [2, 1],
);
assert.deepEqual(
  (await menu(weekend)).slots.map((x) => x.remain),
  [1, 1],
);
let staff = {
  id: 2,
  revision: 1,
  label: names[0],
  deposit: 12,
  enabled: 1,
  blocked: 0,
  exempt: 0,
  workdays: "12345",
  daymax: 1,
  parallelmax: 2,
};
await run("修改档案", staff);
await tech.list("shifts", {}, 401);
assert.equal((await menu(weekend, 1, 2)).slots[0].remain, 0);
await run("修改档案", {
  ...staff,
  revision: 2,
  workdays: "1234567",
  daymax: 12,
  parallelmax: 1,
});
await tech.login("photo0", empPass);
await book(one, { preference: "非授权布景" }, 409);
await book(one, { version: 5 }, 409);
await book(one, { login: "photo3" }, 403);
await book(one, { zoneid: 3 }, 404);
await book(one, { total: 1 }, 409);
await book(one, { phone: "12" }, 400);
await book(one, { memo: "" }, 400);
await book(one, { day: date(30) }, 409);
let index = await race("同一摄影师 8 抢 1", 8, (i) =>
  (i % 2 ? two : one).cmd("预约", req(), [200, 409]),
);
let [a, b] = index % 2 ? [two, one] : [one, two],
  id = (await a.list("orders")).rows[0].id;
assert.equal((await b.list("orders")).summary.total, 0);
await cmd(b, "支付", { id, revision: 1, points: 0, usedpass: 0 }, 403);
await book(
  b,
  { project: 2, opening: "09:00", deposit: 5000, total: 32000 },
  409,
);
await book(
  b,
  { project: 12, opening: "09:30", preference: "电子版", deposit: 0, total: 0 },
  409,
);
await cmd(b, "订阅", req());
await race("并发扣付", 3, () =>
  a.cmd("支付", { id, revision: 1, points: 100, usedpass: 0 }, [200, 409]),
);
assert.equal((await row(tech, id)).preference, null);
assert.equal(await row(other, id), undefined);
await cmd(other, "接单", { id, revision: 2 }, 403);
await race("接单", 3, () => tech.cmd("接单", { id, revision: 2 }, [200, 409]));
assert.equal((await row(tech, id)).phone, "10000000000");
await race("并发退款", 4, () =>
  a.cmd("取消预约", { id, revision: 3 }, [200, 409]),
);
assert((await b.list("notices", { q: "已有空位" })).rows.length);
assert.equal((await row(tech, id)).phone, null);
assert.equal((await a.list("ledger")).summary.net, 30000);
let policy = (await admin.list("policy")).rows[0];
const rules = async (extra) => {
  await run("保存规则", { ...policy, deposit: 0, fixedback: 0, ...extra });
  policy = (await admin.list("policy")).rows[0];
};
await rules({ approval: 1, refund: 80 });
id = (await book(one)).id;
await act(one, "支付", id, { points: 0, usedpass: 1 });
await act(admin, "确认预约", id);
await act(admin, "改派", id, { worker: 3 });
await act(one, "改约", id, { day: date(3), opening: "11:00" });
assert.equal((await row(one, id)).technician, "俞安");
await act(one, "取消预约", id);
assert.equal((await one.list("ledger")).summary.passes, 3);
id = (
  await book(one, { project: 2, opening: "09:00", deposit: 5000, total: 32000 })
).id;
await act(one, "支付", id, { points: 0, usedpass: 1 }, 409);
await act(one, "支付", id, { points: 0, usedpass: 0 });
await act(one, "取消预约", id);
assert.equal((await row(one, id)).returned, 4000);
await rules({ approval: 0, minutes: 15, refund: 100, fixedback: 15 });
let alt = (await book(one, { zoneid: 2 })).id;
await act(one, "支付", alt, { usedpass: 1, points: 0 }, 409);
await act(one, "支付", alt, { usedpass: 0, points: 0 });
await act(one, "取消预约", alt);
assert.equal((await row(one, alt)).returned, 1500);
await rules({ approval: 0, daily: 1, weekly: 1 });
let select = (
  await book(one, {
    day: date(9),
    project: 12,
    deposit: 0,
    total: 0,
    preference: "电子版",
    memo: "样例拍摄单",
  })
).id;
assert.equal((await row(one, select)).stage, "选片");
await book(one, { day: date(9), opening: "11:00" }, 409);
await book(
  one,
  {
    day: date(9 + (new Date(date(9)).getUTCDay() === 0 ? -1 : 1)),
    opening: "11:00",
  },
  409,
);
await act(one, "取消预约", select);
await rules({ daily: 3, weekly: 12, penalty: 1 });
const pause = (
  await run("临时停约", {
    project: 0,
    worker: 2,
    day: date(2),
    opening: "09:00",
    closing: "10:30",
  })
).id;
await book(one, {}, 409);
await run("恢复时段", { id: pause });
id = (await book(one)).id;
sql("update booking set expires='2000-01-01 00:00:00' where id=" + id);
await act(one, "支付", id, { points: 0, usedpass: 0 }, 409);
await rules({ charge: "免定金", minutes: 15 });
let visit = (await book(two, { day: date(1), deposit: 0 })).id;
await act(tech, "接单", visit);
let code = (await row(two, visit)).code;
assert(
  code && !(await row(tech, visit)).code && !(await row(admin, visit)).code,
);
await act(tech, "到店核销", visit, { code }, 409);
sql("update booking set day='" + today + "' where id=" + visit);
await act(tech, "到店核销", visit, { code: "wrong" }, 409);
await act(tech, "到店核销", visit, { code });
assert(!(await row(two, visit)).code);
await act(tech, "到店核销", visit, { code }, 409);
await act(tech, "完成结算", visit, { code, cash: 1 }, 409);
await race("现场结算", 4, () =>
  tech.cmd("完成结算", { id: visit, revision: 3, cash: 300 }, [200, 409]),
);
assert.equal((await row(tech, visit)).phone, null);
assert.equal((await row(tech, visit)).tail, 0);
assert.equal((await two.list("ledger")).summary.cash, 30000);
await act(two, "评价", visit, {
  stars: 5,
  skill: 5,
  liked: 1,
  commentary: "布光自然，陶器质感很好。",
});
await run("回复", { id: 1, revision: 1, reply: "感谢反馈，期待下次服务。" });
let miss = (await book(two, { day: date(1), deposit: 0 })).id;
await act(tech, "接单", miss);
sql("update booking set day='" + date(-1) + "' where id=" + miss);
await act(tech, "爽约", miss);
await two.list("orders", {}, 401);
await two.login("photo3", empPass, "customer");
await book(two, { day: date(7), deposit: 0 }, 409);
assert.equal(
  (await admin.list("accounts", { q: "photo3" })).rows[0].state,
  "受限",
);
await rules({ charge: "摄影师", penalty: 0 });
let assigned = (await book(one, { deposit: 1200, day: date(1) })).id;
await act(one, "支付", assigned, { points: 100, usedpass: 0 });
await rules({ charge: "项目", minutes: 60 });
for (let k = 0; k < 12; k++) {
  const project = k % 3 === 0 ? 12 : k % 3 === 1 ? 2 : 1;
  const value = project === 12 ? 0 : project === 2 ? 32000 : 30000;
  if (k === 6) await rules({ charge: "免定金", approval: 1 });
  if (k === 9) await rules({ charge: "项目", approval: 0 });
  await book(admin, {
    project,
    total: value,
    preference: project === 12 ? "电子版" : "米白",
    worker: project === 2 ? 3 : 2,
    login: "photo" + (k + 4),
    day: date(3 + Math.floor(k / 3) + (k >= 9 ? 1 : 0)),
    opening: project === 12 ? "14:00" : project === 2 ? "10:15" : "16:00",
    zoneid: project === 1 ? 2 : 1,
  });
}
for (let period of ["日", "时段", "月", "年"])
  assert(
    (await admin.list("stats", { period, day: today })).rows.some(
      (x) => x.done > 0,
    ),
  );
for (let k of [
  "gallery",
  "segments",
  "orders",
  "shifts",
  "services",
  "zones",
  "accounts",
  "ledger",
  "policy",
  "pauses",
  "reviews",
  "stats",
  "notices",
  "rank",
  "audit",
])
  console.log(k, (await admin.list(k)).summary.total);
await wait(15500);
assert.equal((await row(one, id)).state, "已超时");
assert((await one.list("notices", { q: "明日到店" })).rows.length);
console.log(
  "自动释放、次日提醒、跨项目冲突、积分及次卡、退款与隐私通过",
  checks,
  "HTTP checks",
);
