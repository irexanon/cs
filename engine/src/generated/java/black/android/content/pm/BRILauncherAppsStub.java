package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILauncherAppsStub {
  public static ILauncherAppsStubStatic getWithException() {
    return CloneReflection.create(ILauncherAppsStubStatic.class, null, true);
  }

  public static ILauncherAppsStubStatic get() {
    return CloneReflection.create(ILauncherAppsStubStatic.class, null, false);
  }

  public static ILauncherAppsStubContext getWithException(final Object caller) {
    return CloneReflection.create(ILauncherAppsStubContext.class, caller, true);
  }

  public static ILauncherAppsStubContext get(final Object caller) {
    return CloneReflection.create(ILauncherAppsStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILauncherAppsStubContext.class);
  }
}
