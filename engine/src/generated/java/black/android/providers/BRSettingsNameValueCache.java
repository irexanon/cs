package black.android.providers;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSettingsNameValueCache {
  public static SettingsNameValueCacheStatic getWithException() {
    return CloneReflection.create(SettingsNameValueCacheStatic.class, null, true);
  }

  public static SettingsNameValueCacheStatic get() {
    return CloneReflection.create(SettingsNameValueCacheStatic.class, null, false);
  }

  public static SettingsNameValueCacheContext getWithException(final Object caller) {
    return CloneReflection.create(SettingsNameValueCacheContext.class, caller, true);
  }

  public static SettingsNameValueCacheContext get(final Object caller) {
    return CloneReflection.create(SettingsNameValueCacheContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SettingsNameValueCacheContext.class);
  }
}
