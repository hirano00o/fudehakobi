# release のビルドで、使っていないコードを消して名前を縮める（R8）ときに、残すものを指定する。

# libmozc.so は、残りのメソッドを名前でまとめて登録する（本家 Mozc の src/android/jni/mozcjni.cc）。
# 使っていないメソッドが 1 つでも消えると登録が失敗するので、すべて残す。
-keep class com.google.android.apps.inputmethod.libs.mozc.session.MozcJni { native <methods>; }

# libfudehakobi_ai.so は、パッケージ名とクラス名を含む関数名でメソッドを探す（native/ai/jni.cc）。
-keep class dev.hirano00o.fudehakobi.ai.NativeCorrector { native <methods>; }

# protobuf の lite 版は、メッセージのフィールドを名前で探す。protobuf の java/lite.md が示す指定。
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
