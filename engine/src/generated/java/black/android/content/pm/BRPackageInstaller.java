package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageInstaller {
  public static PackageInstallerStatic getWithException() {
    return CloneReflection.create(PackageInstallerStatic.class, null, true);
  }

  public static PackageInstallerStatic get() {
    return CloneReflection.create(PackageInstallerStatic.class, null, false);
  }

  public static PackageInstallerContext getWithException(final Object caller) {
    return CloneReflection.create(PackageInstallerContext.class, caller, true);
  }

  public static PackageInstallerContext get(final Object caller) {
    return CloneReflection.create(PackageInstallerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageInstallerContext.class);
  }
}
