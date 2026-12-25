package black.android.providers;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSettingsGlobal {
  public static SettingsGlobalStatic getWithException() {
    return CloneReflection.create(SettingsGlobalStatic.class, null, true);
  }

  public static SettingsGlobalStatic get() {
    return CloneReflection.create(SettingsGlobalStatic.class, null, false);
  }

  public static SettingsGlobalContext getWithException(final Object caller) {
    return CloneReflection.create(SettingsGlobalContext.class, caller, true);
  }

  public static SettingsGlobalContext get(final Object caller) {
    return CloneReflection.create(SettingsGlobalContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SettingsGlobalContext.class);
  }
}
