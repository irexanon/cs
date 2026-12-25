package black.android.providers;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSettings {
  public static SettingsStatic getWithException() {
    return CloneReflection.create(SettingsStatic.class, null, true);
  }

  public static SettingsStatic get() {
    return CloneReflection.create(SettingsStatic.class, null, false);
  }

  public static SettingsContext getWithException(final Object caller) {
    return CloneReflection.create(SettingsContext.class, caller, true);
  }

  public static SettingsContext get(final Object caller) {
    return CloneReflection.create(SettingsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SettingsContext.class);
  }
}
