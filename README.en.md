# PhotoDesk · Studio booking by ZhuaTech

[中文](README.md) · [Operations guide in Chinese](docs/operations.md) · [Non-commercial license](LICENSE)

上海如静知华信息科技有限公司 · [ZhuaTech](https://www.zhuatech.cn/) · 1.0.0

Customers browse original still-life illustrations and book a shoot or a selection session by package, studio, photographer and time. The front desk can enter, confirm, reassign and refund bookings. Photographers see their own schedule, verify a ticket and record the balance collected at the studio.

- Define image counts, preferences, terms and weekday or weekend capacity. The server checks shifts, days off, temporary closures and overlapping work across projects.
- Take deposits from stored credit with optional points, use a prepaid visit or waive the deposit. Unpaid holds expire. Customers can reschedule, cancel or review a completed session.
- Track attendance by day, slot, photographer and project. Export bookings, customer frequency, totals and ledger entries to XLSX.

Single-instance browser deployment with an internal ledger, in-app notices, QR image decoding and browser printing. No WeChat, SMS, external payments, Bluetooth printing or file delivery. Selection appointments are independent of shoots.

## Start

Install Docker Compose v2 and Node.js 24.19.

```sh
node scripts/init-env.js
docker compose up --build -d --wait
```

Open [the staff console](http://127.0.0.1:4460/admin.html) as admin with the generated ADMIN_PASSWORD from the private .env file. Change it, create packages, a studio, photographers, shifts and customers, then open [the customer page](http://127.0.0.1:4460/). All times use Asia/Shanghai. Keep .env and backups private.

Vue 3.5, Vite 8, local Wind assets, Java 21, Spring Boot 4, Flyway, MySQL 8.4 and NGINX. The [CI workflow](.github/workflows/check.yml) builds and tests an isolated installation. Run integration tests only against a fresh disposable QA database.

## Screens from the running application

All people, tickets and appointments are synthetic. The three still-life illustrations in test may be redistributed with this project.

![Bookings](docs/images/orders-1440.png)

![Mobile calendar](docs/images/menu-390.png)

![Portfolio and availability](docs/images/menu-1440.png)

![Front desk](docs/images/orders-1366.png)

![Mobile bookings](docs/images/orders-390.png)

![Booking details](docs/images/detail-1440.png)

![Mobile details](docs/images/detail-390.png)

![Session packages](docs/images/services.png)

![Package editor](docs/images/service-form.png)

![Portfolio settings](docs/images/gallery.png)

![Original still life](docs/images/sample.png)

![Studios](docs/images/zones.png)

![Custom time slots](docs/images/segments.png)

![Photographer shifts](docs/images/shifts.png)

![New shift](docs/images/roster.png)

![Accounts](docs/images/accounts.png)

![Booking rules](docs/images/policy.png)

![Small-screen booking](docs/images/menu-360.png)

![Preferences](docs/images/preferences.png)

![My bookings](docs/images/myorders.png)

![Deposit](docs/images/pay.png)

![Disposable test ticket](docs/images/customer-ticket.png)

![Cancellation](docs/images/cancel.png)

![Customer ledger](docs/images/wallet.png)

![Customer inbox](docs/images/messages.png)

![Photographer workspace](docs/images/tech.png)

![Accepted booking](docs/images/accepted.png)

![My shifts](docs/images/calendar.png)

![Studio ledger](docs/images/ledger.png)

![Session totals](docs/images/stats.png)

![Customer frequency](docs/images/rank.png)

![Feedback](docs/images/reviews.png)

![Studio inbox](docs/images/notices.png)

![Audit log](docs/images/audit.png)

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-photodesk/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
