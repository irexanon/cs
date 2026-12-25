package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageUserState {
  public static PackageUserStateStatic getWithException() {
    return CloneReflection.create(PackageUserStateStatic.class, null, true);
  }

  public static PackageUserStateStatic get() {
    return CloneReflection.create(PackageUserStateStatic.class, null, false);
  }

  public static PackageUserStateContext getWithException(final Object caller) {
    return CloneReflection.create(PackageUserStateContext.class, caller, true);
  }

  public static PackageUserStateContext get(final Object caller) {
    return CloneReflection.create(PackageUserStateContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageUserStateContext.class);
  }
}
