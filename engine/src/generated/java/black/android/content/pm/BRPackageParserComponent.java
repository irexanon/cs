package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserComponent {
  public static PackageParserComponentStatic getWithException() {
    return CloneReflection.create(PackageParserComponentStatic.class, null, true);
  }

  public static PackageParserComponentStatic get() {
    return CloneReflection.create(PackageParserComponentStatic.class, null, false);
  }

  public static PackageParserComponentContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserComponentContext.class, caller, true);
  }

  public static PackageParserComponentContext get(final Object caller) {
    return CloneReflection.create(PackageParserComponentContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserComponentContext.class);
  }
}
