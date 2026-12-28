package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageInstallerSessionParamsLOLLIPOP {
  public static PackageInstallerSessionParamsLOLLIPOPStatic getWithException() {
    return CloneReflection.create(PackageInstallerSessionParamsLOLLIPOPStatic.class, null, true);
  }

  public static PackageInstallerSessionParamsLOLLIPOPStatic get() {
    return CloneReflection.create(PackageInstallerSessionParamsLOLLIPOPStatic.class, null, false);
  }

  public static PackageInstallerSessionParamsLOLLIPOPContext getWithException(final Object caller) {
    return CloneReflection.create(PackageInstallerSessionParamsLOLLIPOPContext.class, caller, true);
  }

  public static PackageInstallerSessionParamsLOLLIPOPContext get(final Object caller) {
    return CloneReflection.create(PackageInstallerSessionParamsLOLLIPOPContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageInstallerSessionParamsLOLLIPOPContext.class);
  }
}
