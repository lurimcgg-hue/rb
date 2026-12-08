# RevonMC 2.2.0

Paper **1.21.x / 26.x** — Java 21+ — خفيف على المعالج والرامات (بدون مهام متكررة).

## البناء
`mvn clean package` → `target/RevonMC.jar` → ضعه في `plugins/` (أو من GitHub Actions: تبويب Actions ← Artifacts).

## ما الجديد في 2.2.0
- **ᴄʟᴀɴʀᴇᴠᴏɴ** — نظام الكلانات `/clan` (انظر القسم أدناه) مع دعم PlaceholderAPI.

## (2.1.0) كل شيء في بلوقن واحد
- **ᴋɪᴛꜱʀᴇᴠᴏɴ** — نظام الكيتس (`/kit`) مدمج داخل RevonMC، مبني على PlayerKits2 للمطور Ajneb97 (رخصة MIT، انظر `LICENSE-PlayerKits2`). كل رسائله وقوائمه بالستايل الذهبي.
- **ᴄᴏᴍʙᴀᴛʀᴇᴠᴏɴ** — نظام الكومبات: تاق قتال 15 ثانية + شريط تقدم في الأكشن بار، منع دخول السيف زون، منع الأوامر، ومن يخرج وقت القتال تنزل أغراضه ويموت.

## الأوامر
| الأمر | الصلاحية | الوظيفة |
|---|---|---|
| `/clan` `/clans` · `/cc` | `revon.clan.use` (افتراضي للكل) | الكلانات وشات الكلان |
| الأمر | الصلاحية | الوظيفة |
|---|---|---|
| `/ta <نص>` | `revon.ta` | عنوان ذهبي **ʀᴇᴠᴏɴ ᴍᴄ** + النص لكل اللاعبين مع صوت XP |
| `/offpl` `/offplugin` · `/onpl` `/onplugin` | `revon.plugins` | إخفاء/إظهار رد `/pl` (غير المصرح لهم يظهر لهم رسالة المنع) |
| `/setspwan` · `/spawn` (القديم `/setspwan` · `/spwan` يشتغل أيضاً) | `revon.spawn.set` (أوب فقط) · `revon.spawn.use` (الكل) | `/setspwan` يحدد مكان واحد لدخول اللاعب وموته و`/spwan` · الانتقال بعد 5 ثواني مع صوت XP |
| `/antispam on/off` | `revon.antispam` | فاصل 3 ثواني + منع تكرار نفس الرسالة أكثر من 3 مرات |
| `/fly` `/heal` `/feed` `/gm` | `revon.fly` `.heal` `.feed` `.gm` | (على غيرك: `revon.others`) |
| `/vanish` `/v` | `revon.vanish` | اختفاء كامل (`revon.vanish.see` يرى المختفين) |
| `/clearchat` | `revon.clearchat` | مسح الشات (`revon.clearchat.bypass` يتخطى) |
| `/broadcast` `/bc` | `revon.broadcast` | إعلان للسيرفر |
| `/ping` `/rules` `/discord` `/dis` | الكل | بنق، القوانين، رابط الديسكورد |
| `/tpall` | `revon.tpall` | نقل الجميع إليك |
| `/sethome` `/home` `/delhome` `/homes` | `revon.home.set/use/delete/list` | البيوت (الحد 3، `revon.homes.unlimited` بلا حد) |
| `/antiop on/off/status/whitelist` | الوايت ليست فقط | من يكتب `/op` أو `/deop` وهو خارج الوايت ليست → **kick** + تقرير ديسكورد |
| `/anticmd on/off/status/whitelist/add/remove/list` | الوايت ليست فقط | من يكتب أمراً محمياً (`//cut` `//air` `/kill` `/killall` `/ta`) → **kick** + تقرير ديسكورد |
| `/kit` `/kits` | الكل | فتح قائمة الكيتس |
| `/kit create/edit/give/delete/reset/preview/open/reload/verify` | `playerkits.admin` | إدارة الكيتس (كل كيت صلاحيته `playerkits.kit.<اسم>` إذا فعّلت permission_required) |
| `/revon reload` · `/revon webhooktest` | `revon.admin` | إعادة تحميل الملفات / اختبار الويب هوك |
| أوامرك من `custom-commands.yml` | `revon.cmd.<اسم>` | مثل `/keyall name` (يتخطى الـ cooldown: `revon.cmd.bypass`) |

صلاحيات أخرى: `revon.combat.bypass` (لا تاق ولا قيود كومبات)، `revon.protection.notify` (تنبيه الستاف بالطرد)، `revon.v.cmd` (**كل أمر يكتبه صاحبها يُرسل لديسكورد** بشكل `name: /cmd`، افتراضها false)، `revon.*` (كل شيء ما عدا `revon.v.cmd`).

## الملفات (plugins/RevonMC)
`config.yml` عام · `ta.yml` · `spawn.yml` · `antispam.yml` · `antiop.yml` · `anticmd.yml` · `discord.yml` · `webhook.yml` · `joinquit.yml` (دخول/خروج/قتل) · `custom-commands.yml` · `combat.yml` (الكومبات) · البيانات: `data.yml` `homes-data.yml`

بعد أي تعديل: `/revon reload`. عند تحديث البلوقن تُضاف الإعدادات الجديدة للملفات تلقائياً (القيم الموجودة لا تتغير).

## الكومبات (`combat.yml`)
- الضرب بين لاعبين (يشمل السهام) يعطي التاق للاثنين، ويظهر في الأكشن بار: `اسم الخصم ┃ ▪▪▪▪▪`.
- **السيف زون**: يمنع الدخول (ويرجّع اللاعب للخلف). يدعم: WorldGuard (أي ريجن اسمه يحتوي `spawn` أو `safe_zone`) · أو دائرة حول `/setspwan` (`spawn-radius`) · أو مناطق مكعبة بالإحداثيات (`safe-zones.regions`).
- **الأوامر** ممنوعة أثناء القتال (استثناءات في `allowed-commands`).
- **الخروج أثناء القتال**: إعلان + نزول كل الأغراض + موت. القتل يعطي عنوان KILL والمقتول عنوان DEATH وينتهي التاق.
- يشتغل بدون أي مهمة متكررة إلا وقت وجود لاعب في القتال.

## ملفات الكيتس (`plugins/RevonMC/kits-system/`)
`config.yml` · `messages.yml` · `inventory.yml` · `kits/*.yml` · `players/` (بيانات اللاعبين). تعديل الكيتس: `/kit edit <kit>` ثم `/kit reload` أو `/revon reload`.

## الحقوق
RevonMC © Revon MC. وحدة الكيتس مشتقة من PlayerKits2 © 2022 Ajneb97 بترخيص MIT (نص الترخيص في `LICENSE-PlayerKits2` ويجب إبقاؤه).

## الكلانات (`clan.yml` + `clans-data.yml`)
`/clan create <name> <tag>` · `invite` · `accept [clan]` · `deny` · `leave` · `kick` · `promote` / `demote` (ضابط) · `transfer` · `info [clan]` · `members` · `list` · `tag` · `rename` · `ff` (الضرر بين الأعضاء) · `chat` أو `/cc <رسالة>` · `disband confirm` · `/clan admin disband <clan>`.
الرتب: قائد > ضابط > عضو (الضابط يدعو ويطرد الأعضاء ويبدّل الـ ff). الصلاحيات: `revon.clan.use` `revon.clan.create` `revon.clan.admin` `revon.clan.spy` (يشوف شات كل الكلانات).

**PlaceholderAPI:** `%revon_clan%` اسم الكلان · `%revon_clan_tag%` التاق · `%revon_clan_formatted%` التاق بالشكل المنسق (يتغير من `placeholders.formatted` في `clan.yml`، افتراضياً `&8[&6TAG&8]`) · وإضافية: `%revon_clan_role%` `%revon_clan_members%` `%revon_clan_online%` `%revon_clan_owner%` `%revon_clan_has%`. إذا اللاعب بدون كلان ترجع فاضية (قابل للتغيير).

## الحقوق والتراخيص
- RevonMC © Revon MC.
- وحدة الكيتس مشتقة من PlayerKits2 © Ajneb97 بترخيص MIT (`LICENSE-PlayerKits2`).
