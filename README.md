# أمان — السورس الكامل (لايت + برو)

ريبو خاص بتطبيق أمان: موديول منطق واحد مشترك (`:core`) ونسختين بيتغلّفوا حواليه.

| النسخة | الموديول | applicationId | الاسم |
| --- | --- | --- | --- |
| أمان لايت | `:app-lite` | `com.aistudio.aman.lite` | أمان لايت |
| أمان برو | `:app-pro` | `com.aistudio.aman.pro` | أمان برو |

## البناء
```bash
gradle :app-lite:assembleDebug -PamanAbi=arm64-v8a   # أمان لايت
gradle :app-pro:assembleDebug  -PamanAbi=arm64-v8a   # أمان برو
```
- JDK 17، Android SDK platform 36، Gradle 9.3.1 (مفيش `gradlew` في المشروع).
- الناتج: `app-lite/build/outputs/apk/debug/app-lite-debug.apk` و`app-pro/build/outputs/apk/debug/app-pro-debug.apk`.
- الاختبارات: `gradle :core:testDebugUnitTest` (فيها اختبارات رسم بتطلع PNG في `/tmp/aman-shots`).

## التوقيع
البناء بيوقّع من `debug.keystore` في جذر المشروع (شوف `signingConfigs` في موديولي التطبيقين). **المفتاح مش في الريبو** عن قصد. لو مش موجود، إما تشيل بلوك `signingConfigs` وتستخدم مفتاح الديبج الافتراضي، أو تعمل ملف بالمكان ده:
```bash
keytool -genkeypair -v -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```
لو وقّعت بمفتاح مختلف، الـAPK مش هيركب فوق نسخة متثبتة قبله.

## السيرفر (Supabase)
- الإعدادات في `core/src/main/java/com/example/data/Supa.kt` (`URL_BASE` و`KEY`؛ الـKEY هو المفتاح العام publishable الموجود في كل APK، مش سر).
- السكربتات في `supabase/` وبتتنفّذ بالترتيب: `schema.sql` → `activation_codes.sql` → `accounts.sql` → `plans.sql`. و`admin.html` صفحة إدارة الأكواد.

## موديلات الصوت
مش في الريبو: التطبيق بينزّلها وقت التشغيل.
- لايت (~١٢٠ ميجا): روابط Hugging Face في `core/src/main/java/com/example/ml/LiveTranscript.kt` (`BASE_BASE`)، وبتتحفظ في `files/whisper-tiny/`.
- برو (~٣٣٩ ميجا): في `core/src/main/java/com/example/ml/SherpaStreaming.kt`، وبتتحفظ في `files/sherpa-streaming/`.

## اللي مش في الريبو
`build/`، الكاش، `local.properties`، `debug.keystore`، وأي APK — وكلها مش محتاجة تتحط.
