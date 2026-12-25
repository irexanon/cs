package black.android.providers;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSettingsSystem {
  public static SettingsSystemStatic getWithException() {
    return CloneReflection.create(SettingsSystemStatic.class, null, true);
  }

  public static SettingsSystemStatic get() {
    return CloneReflection.create(SettingsSystemStatic.class, null, false);
  }

  public static SettingsSystemContext getWithException(final Object caller) {
    return CloneReflection.create(SettingsSystemContext.class, caller, true);
  }

  public static SettingsSystemContext get(final Object caller) {
    return CloneReflection.create(SettingsSystemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SettingsSystemContext.class);
  }
}
