# أمان لايت — سورس كامل لبناء نسخة واحدة

ده باكدج مستقل لنسخة **أمان لايت** بس (applicationId `com.aistudio.aman.lite`). فيه نسخته الكاملة من `:core` وموديول `:app-lite`، ومفيش موديول التطبيق التاني خالص.

## أمر البناء الوحيد
```bash
gradle :app-lite:assembleDebug -PamanAbi=arm64-v8a
```
الناتج: `app-lite/build/outputs/apk/debug/app-lite-debug.apk`.


المشروع فيه موديول واحد للمنطق (`:core`) وموديول تطبيق واحد (`:app-lite`) بيطلّع نسخة **أمان لايت** (`com.aistudio.aman.lite`).

## المطلوب على الجهاز
- JDK 17
- Android SDK: platform 36 (compileSdk 36)، build-tools حديثة، `ANDROID_HOME` مظبوط
- Gradle 9.3.1 (المشروع مفيهوش `gradlew`، فبنستخدم Gradle مباشرة)

## أوامر البناء (النسخة دي بس)
```bash
gradle :app-lite:assembleDebug -PamanAbi=arm64-v8a
```
- `-PamanAbi=arm64-v8a` بيخلي البناء لمستوى معالج واحد بس، وده اللي بيطلّع APK بحجم ~74 ميجا. لو شلته هيبني كل المستويات والحجم هيكبر.
- الناتج: `app-lite/build/outputs/apk/debug/app-lite-debug.apk`.
- الاختبارات: `gradle :core:testDebugUnitTest` (فيه اختبارات رسم للشاشات بتطلع صور PNG في `/tmp/aman-shots`، واختبارات لمنطق الرن والاهتزاز).

## مفتاح التوقيع
البناء بيوقّع من `debug.keystore` في جذر المشروع (شوف `signingConfigs` في `app-lite/build.gradle.kts` و`app-pro/build.gradle.kts`). الملف **مش موجود في الأرشيف** لأنه مفتاح توقيع. لو مش موجود، البناء هيفشل عند خطوة التوقيع. أسهل حل: تشيل بلوك `signingConfigs` وتسيب `signingConfig = signingConfigs.getByName("debug")` (مفتاح الديبج الافتراضي بتاع الجهاز)، أو تعمل ملف بالمكان ده:
```bash
keytool -genkeypair -v -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```
مهم: لو وقّعت بمفتاح مختلف، الـAPK مش هيركب فوق النسخة المتركّبة عنده — لازم تمسحها الأول.

## إعدادات السيرفر (Supabase)
- المشروع: `core/src/main/java/com/example/data/Supa.kt` — فيه `URL_BASE` و`KEY`. الـ`KEY` هو المفتاح العام (publishable/anon) وموجود جوّه كل APK أصلاً، ومش سر.
- سكربتات قاعدة البيانات في مجلد `supabase/`: `accounts.sql` (الحسابات والجلسات — لازم يتنفّذ مرة في SQL Editor)، و`activation_codes.sql` (أكواد التفعيل).
- `supabase/admin.html` صفحة إدارة الأكواد (بتسجّل دخول بإيميل الأدمن).

## موديلات الصوت
الموديلات **مش** في السورس ومش في الـAPK: التطبيق بينزّلها وقت التشغيل.
- موديل لايت (~١٢٠ ميجا): من Hugging Face، روابطه في `core/src/main/java/com/example/ml/LiveTranscript.kt` (`BASE_BASE`)، وبيتحفظ في مجلد التطبيق `files/whisper-tiny/`.
- موديل برو (~٣٣٩ ميجا): في `core/src/main/java/com/example/ml/SherpaStreaming.kt`، وبيتحفظ في `files/sherpa-streaming/`.
- مفيش حاجة محتاجة تتحط في السورس — كارت التنزيل في التطبيق هو اللي بيجيبها.

## اللي مش موجود في الأرشيف
- مجلدات البناء والكاش: `build/`, `.gradle/`, `.kotlin/`
- `local.properties` (فيه مسار الـSDK الخاص بالجهاز اللي بنى)
- `debug.keystore` (مفتاح التوقيع)
- ملفات APK جاهزة
- موديلات الصوت الكبيرة (أصلاً مش في السورس)
