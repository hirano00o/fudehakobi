package com.google.android.apps.inputmethod.libs.mozc.session;

/**
 * libmozc.so の入口。
 *
 * <p>パッケージ名とクラス名は、本家 Mozc の src/android/jni/mozcjni.cc が固定で参照するため変えられない。
 */
public final class MozcJni {
  static {
    System.loadLibrary("mozc");
  }

  private MozcJni() {}

  /** 残りのメソッドを登録する。ほかのメソッドより先に 1 回だけ呼ぶ。 */
  public static native boolean initialize();

  public static native boolean onPostLoad(String userProfileDirectory, String dataFilePath);

  public static native byte[] evalCommand(byte[] command);

  public static native String getDataVersion();
}
