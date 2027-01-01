export const titles = {
  services: "项目套餐",
  orders: "预约管理",
  menu: "摄影预约",
};
export const columns = {
  services:
    "title category stage state price deposit duration capacity weekend",
};
export const labels = {
  id: "编号",
  stage: "预约环节",
  shots: "套餐张数",
  daycap: "每日总量",
  prompt: "选项名称",
  variants: "选项（用 / 分隔）",
  title: "套餐名称",
  category: "摄影主题",
  price: "项目价",
  deposit: "定金",
  duration: "时长（分钟）",
  capacity: "平日容量",
  weekend: "周末容量",
  opening: "开始",
  closing: "结束",
  weekdays: "星期（周一至日为 1–7）",
  question: "填写项",
  mandatory: "必填",
  charsmax: "字数上限",
  instructions: "预约须知",
  enabled: "开放",
  state: "状态",
};
export const money = ["price", "deposit"];
export const yuan = (n) => "¥" + (Number(n || 0) / 100).toFixed(2);
export const number = (k) =>
  money.includes(k) || ["duration", "capacity", "weekend"].includes(k);
export const filters = { services: ["启用", "暂停"] };
export const name = (k) => labels[k];
const yes = { 0: "否", 1: "是" };
export const choices = {
  stage: { 拍摄: "拍摄", 选片: "选片" },
  mandatory: yes,
  enabled: yes,
};
export const fields = {
  保存项目:
    "title category stage shots price deposit duration opening closing weekdays capacity weekend daycap prompt variants question mandatory charsmax instructions enabled",
};
export const types = (k) =>
  ["opening", "closing"].includes(k)
    ? "time"
    : k.toLowerCase().includes("password")
      ? "password"
      : k === "day"
        ? "date"
        : "text";
export const show = (r, k) =>
  r[k] == null || r[k] === ""
    ? "—"
    : money.includes(k)
      ? yuan(r[k])
      : (choices[k]?.[r[k]] ??
        String(r[k]).replace(/^(\d{4}-\d\d-\d\d)T/, "$1 "));
Object.assign(titles, {
  zones: "门店管理",
  segments: "分时容量",
  gallery: "作品与封面",
  shifts: "摄影师排班",
  pauses: "临时停约",
  accounts: "账号与会员",
  ledger: "收支流水",
  notices: "站内通知",
  reviews: "客户评价",
  rank: "客户频次",
  stats: "履约统计",
  policy: "预约规则",
  audit: "操作日志",
});
Object.assign(columns, {
  segments: "title weekdays opening closing capacity weekend state",
  gallery: "caption purpose title state",
  orders: "title stage state day span area technician total",
  zones: "area state fee",
  shifts: "technician title area weekdays opening closing state",
  pauses: "title technician day opening closing",
  accounts: "label kind state balance points passes",
  ledger: "label state booking delta cash balance created",
  notices: "content created",
  reviews: "title technician stars skill commentary reply",
  rank: "label orders done missed revenue",
  stats: "title technician orders done missed revenue",
  policy: "charge days daily weekly minutes refund",
  audit: "event actor target state created",
});
Object.assign(labels, {
  zoneid: "门店",
  project: "项目",
  worker: "摄影师",
  area: "门店",
  fee: "场地费",
  preference: "预约选项",
  workdays: "出勤日（1–7）",
  daymax: "每日接单上限",
  parallelmax: "同档并发上限",
  shop: "次卡门店",
  purpose: "用途",
  caption: "作品名",
  contact: "联系人",
  phone: "手机",
  day: "日期",
  span: "预约时段",
  technician: "摄影师",
  total: "总价",
  tail: "应收尾款",
  paid: "已付定金",
  returned: "已退金额",
  usedpoints: "积分抵扣",
  usedpass: "次卡抵扣",
  label: "姓名",
  kind: "角色",
  login: "账号",
  password: "新密码",
  oldpassword: "当前密码",
  balance: "储值余额",
  points: "积分",
  passes: "次卡次数",
  scopeid: "次卡项目",
  exempt: "免定金",
  blocked: "限制预约",
  amount: "入账金额",
  booking: "单号",
  delta: "储值变动",
  cash: "实收尾款",
  created: "创建时间",
  updated: "更新时间",
  expires: "支付截止",
  content: "通知内容",
  stars: "项目评分",
  skill: "摄影师评分",
  liked: "点赞",
  commentary: "评价",
  reply: "回复",
  orders: "有效预约",
  done: "已完成",
  missed: "爽约",
  revenue: "完工金额",
  days: "提前天数",
  todayok: "可约当天",
  daily: "每日上限",
  weekly: "每周上限",
  minutes: "支付时限（分）",
  pending: "待付计入限次",
  approval: "人工确认",
  cardonly: "仅限持卡",
  charge: "定金方式",
  cancelmin: "改退提前（分）",
  refund: "退款比例（%）",
  fixedback: "固定退款（优先）",
  penalty: "爽约限制阈值",
  event: "操作",
  actor: "操作人",
  target: "对象",
  memo: "备注",
  code: "核销码",
});
money.push(
  "amount",
  "fee",
  "total",
  "tail",
  "paid",
  "returned",
  "balance",
  "delta",
  "cash",
  "revenue",
  "fixedback",
);
Object.assign(filters, {
  orders: "待支付 待确认 待接单 已接单 已到店 已完成 爽约 已取消 已超时".split(
    " ",
  ),
  accounts: ["启用", "冻结", "受限"],
  gallery: filters.services,
  segments: filters.services,
  zones: filters.services,
  shifts: filters.services,
  ledger: ["入账", "定金", "退款", "尾款"],
  audit: ["成功", "失败", "拒绝"],
});
Object.assign(choices, {
  purpose: { 作品: "作品", 广告封面: "广告封面", 须知封面: "须知封面" },
  kind: { customer: "客户", tech: "摄影师" },
  charge: Object.fromEntries(
    "项目 摄影师 统一 全款 场地费 免定金".split(" ").map((k) => [k, k]),
  ),
  todayok: yes,
  pending: yes,
  approval: yes,
  cardonly: yes,
  blocked: yes,
  exempt: yes,
  liked: yes,
  usedpass: yes,
  stars: { 1: 1, 2: 2, 3: 3, 4: 4, 5: 5 },
  skill: { 1: 1, 2: 2, 3: 3, 4: 4, 5: 5 },
});
Object.assign(fields, {
  保存时段: "project weekdays opening closing capacity weekend enabled",
  保存样片: "project caption purpose enabled",
  保存门店: "area fee enabled",
  保存排班: "worker project zoneid weekdays opening closing enabled",
  临时停约: "day worker project opening closing",
  新增账号: "login label kind password deposit",
  修改档案: "label deposit exempt blocked enabled",
  改密: "oldpassword password",
  重置密码: "password",
  入账: "amount points passes scopeid shop memo",
  保存规则:
    "days todayok weekdays daily weekly minutes pending approval cardonly charge deposit cancelmin refund fixedback penalty",
  预约: "contact phone preference memo",
  改派: "worker",
  改约: "day opening",
  支付: "points usedpass",
  到店核销: "code",
  完成结算: "cash",
  评价: "stars skill liked commentary",
  回复: "reply",
});
