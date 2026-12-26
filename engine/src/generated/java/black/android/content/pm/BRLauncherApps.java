package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLauncherApps {
  public static LauncherAppsStatic getWithException() {
    return CloneReflection.create(LauncherAppsStatic.class, null, true);
  }

  public static LauncherAppsStatic get() {
    return CloneReflection.create(LauncherAppsStatic.class, null, false);
  }

  public static LauncherAppsContext getWithException(final Object caller) {
    return CloneReflection.create(LauncherAppsContext.class, caller, true);
  }

  public static LauncherAppsContext get(final Object caller) {
    return CloneReflection.create(LauncherAppsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LauncherAppsContext.class);
  }
}
