package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserPermission {
  public static PackageParserPermissionStatic getWithException() {
    return CloneReflection.create(PackageParserPermissionStatic.class, null, true);
  }

  public static PackageParserPermissionStatic get() {
    return CloneReflection.create(PackageParserPermissionStatic.class, null, false);
  }

  public static PackageParserPermissionContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserPermissionContext.class, caller, true);
  }

  public static PackageParserPermissionContext get(final Object caller) {
    return CloneReflection.create(PackageParserPermissionContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserPermissionContext.class);
  }
}
