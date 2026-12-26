package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserPie {
  public static PackageParserPieStatic getWithException() {
    return CloneReflection.create(PackageParserPieStatic.class, null, true);
  }

  public static PackageParserPieStatic get() {
    return CloneReflection.create(PackageParserPieStatic.class, null, false);
  }

  public static PackageParserPieContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserPieContext.class, caller, true);
  }

  public static PackageParserPieContext get(final Object caller) {
    return CloneReflection.create(PackageParserPieContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserPieContext.class);
  }
}
