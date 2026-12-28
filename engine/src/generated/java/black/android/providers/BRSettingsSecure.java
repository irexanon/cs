package black.android.providers;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSettingsSecure {
  public static SettingsSecureStatic getWithException() {
    return CloneReflection.create(SettingsSecureStatic.class, null, true);
  }

  public static SettingsSecureStatic get() {
    return CloneReflection.create(SettingsSecureStatic.class, null, false);
  }

  public static SettingsSecureContext getWithException(final Object caller) {
    return CloneReflection.create(SettingsSecureContext.class, caller, true);
  }

  public static SettingsSecureContext get(final Object caller) {
    return CloneReflection.create(SettingsSecureContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SettingsSecureContext.class);
  }
}
