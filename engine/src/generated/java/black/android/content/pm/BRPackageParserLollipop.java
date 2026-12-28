package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserLollipop {
  public static PackageParserLollipopStatic getWithException() {
    return CloneReflection.create(PackageParserLollipopStatic.class, null, true);
  }

  public static PackageParserLollipopStatic get() {
    return CloneReflection.create(PackageParserLollipopStatic.class, null, false);
  }

  public static PackageParserLollipopContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserLollipopContext.class, caller, true);
  }

  public static PackageParserLollipopContext get(final Object caller) {
    return CloneReflection.create(PackageParserLollipopContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserLollipopContext.class);
  }
}
