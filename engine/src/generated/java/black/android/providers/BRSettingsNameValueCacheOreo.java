package black.android.providers;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSettingsNameValueCacheOreo {
  public static SettingsNameValueCacheOreoStatic getWithException() {
    return CloneReflection.create(SettingsNameValueCacheOreoStatic.class, null, true);
  }

  public static SettingsNameValueCacheOreoStatic get() {
    return CloneReflection.create(SettingsNameValueCacheOreoStatic.class, null, false);
  }

  public static SettingsNameValueCacheOreoContext getWithException(final Object caller) {
    return CloneReflection.create(SettingsNameValueCacheOreoContext.class, caller, true);
  }

  public static SettingsNameValueCacheOreoContext get(final Object caller) {
    return CloneReflection.create(SettingsNameValueCacheOreoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SettingsNameValueCacheOreoContext.class);
  }
}
