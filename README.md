# 知华科技 · PhotoDesk 摄影预约系统

[English](README.en.md) · [部署与操作手册](docs/operations.md) · [非商用许可](LICENSE)

上海如静知华信息科技有限公司 · [知华科技](https://www.zhuatech.cn/) · 1.0.0

顾客先看样片，再选择拍摄或选片套餐、门店、摄影师和时间。前台可以代约、确认、改派及核对退款。摄影师登录后查看自己的班次与预约，到店核销并登记尾款。

- 每套项目可配置张数、布景等选项、须知、费用和分时容量。个人轮休、临时停约和跨项目档期在提交时重新检查。
- 定金可免付，也可使用储值与积分或次卡。支持支付超时释放、改约、取消、爽约限制和按客户查账。
- 电脑和手机共用浏览器界面。按日期、时段、摄影师和项目核对履约数据，支持 Excel 导出。

独立单实例部署。仅支持内部账本、站内通知、二维码图片识别与浏览器打印。未对接微信、短信、第三方支付、蓝牙打印或底片交付。选片单独约，和拍摄单不自动关联。

## 启动

准备 Docker Compose v2 与 Node.js 24.19。

```sh
node scripts/init-env.js
docker compose up --build -d --wait
```

从私有 .env 中取得 ADMIN_PASSWORD，以 admin 登录[管理端](http://127.0.0.1:4460/admin.html)并修改密码。依次配置套餐、门店、摄影师、排班及客户账号，再打开[客户入口](http://127.0.0.1:4460/)。时间按上海时区处理。请勿提交环境配置和备份。

技术栈为 Vue 3.5、Vite 8、本地 Wind、Java 21、Spring Boot 4、Flyway、MySQL 8.4 与 NGINX。[持续集成](.github/workflows/check.yml)使用隔离实例构建和验收。测试会调整订单时间，仅在全新测试库执行。

## 运行截图

以下为桌面浏览器与手机尺寸视口的运行截图。账号、凭证和订单均为虚构测试数据。test 中三幅原创静物图可随本项目公开再分发。

![预约管理](docs/images/orders-1440.png)

![手机选档](docs/images/menu-390.png)

![样片与档期](docs/images/menu-1440.png)

![前台列表](docs/images/orders-1366.png)

![手机预约单](docs/images/orders-390.png)

![预约详情](docs/images/detail-1440.png)

![手机详情](docs/images/detail-390.png)

![拍摄与选片套餐](docs/images/services.png)

![套餐编辑](docs/images/service-form.png)

![作品与封面](docs/images/gallery.png)

![原创静物示意](docs/images/sample.png)

![门店](docs/images/zones.png)

![分时容量](docs/images/segments.png)

![摄影师排班](docs/images/shifts.png)

![新增班次](docs/images/roster.png)

![账号与会员](docs/images/accounts.png)

![预约规则](docs/images/policy.png)

![小屏预约](docs/images/menu-360.png)

![拍摄需求](docs/images/preferences.png)

![我的预约](docs/images/myorders.png)

![储值或次卡](docs/images/pay.png)

![测试预约凭证](docs/images/customer-ticket.png)

![取消与退还](docs/images/cancel.png)

![会员收支](docs/images/wallet.png)

![客户消息](docs/images/messages.png)

![摄影师工作台](docs/images/tech.png)

![接单详情](docs/images/accepted.png)

![我的排班](docs/images/calendar.png)

![收支流水](docs/images/ledger.png)

![履约统计](docs/images/stats.png)

![客户频次](docs/images/rank.png)

![客户评价](docs/images/reviews.png)

![前台通知](docs/images/notices.png)

![操作日志](docs/images/audit.png)

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-photodesk/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
