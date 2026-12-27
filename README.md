# ফানি শর্ট স্টুডিও (Funny Short Studio)

এই প্রজেক্টে **GitHub Actions** সেটআপ করা আছে, যাতে গিটহাবে কোড পুশ করলেই সরাসরি **APK** তৈরি হয়ে যায়।

## ১. Debug APK তৈরি (কোনো সেটআপ ছাড়াই)
1. প্রজেক্টটি GitHub রিপোজিটরিতে পুশ করুন (`main` বা `master` ব্রাঞ্চে)।
2. GitHub-এ **Actions** ট্যাবে যান।
3. **Build Android APK** ওয়ার্কফ্লো শেষ হলে নিচের **Artifacts** অংশ থেকে **`FunnyShortStudio-debug-apk`** ডাউনলোড করে আনজিপ করুন।
4. ভেতরে থাকা `.apk` ফাইলটি সরাসরি অ্যান্ড্রয়েড ফোনে ইনস্টল করা যাবে।

চাইলে **Actions → Build Android APK → Run workflow** চেপেও যেকোনো সময় নতুন APK বানাতে পারবেন।

## ২. Signed Release APK তৈরি (ঐচ্ছিক)
রিলিজ APK বানাতে চাইলে GitHub রিপোজিটরির **Settings → Secrets and variables → Actions**-এ নিচের ৩টি Secret যোগ করুন:

- `KEYSTORE_BASE64`: আপনার `.jks` কীস্টোর ফাইলের base64 টেক্সট (কী অ্যালিয়াস অবশ্যই `upload` হতে হবে)
- `STORE_PASSWORD`: কীস্টোরের পাসওয়ার্ড
- `KEY_PASSWORD`: কী-এর পাসওয়ার্ড

এই ৩টি Secret সেট করা থাকলে একই ওয়ার্কফ্লো থেকে **`FunnyShortStudio-release-apk`** আর্টিফ্যাক্টও তৈরি হয়ে যাবে।

## নোট
- কোনো API key ছাড়াই এই APK বিল্ড হবে।
- অ্যাপের বিল্ডের জন্য JDK 21, Gradle 9.3.1 এবং Android SDK API 37 ব্যবহার করা হয়েছে (ওয়ার্কফ্লোতে সব স্বয়ংক্রিয়ভাবে সেটআপ হয়)।
