package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserNougat {
  public static PackageParserNougatStatic getWithException() {
    return CloneReflection.create(PackageParserNougatStatic.class, null, true);
  }

  public static PackageParserNougatStatic get() {
    return CloneReflection.create(PackageParserNougatStatic.class, null, false);
  }

  public static PackageParserNougatContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserNougatContext.class, caller, true);
  }

  public static PackageParserNougatContext get(final Object caller) {
    return CloneReflection.create(PackageParserNougatContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserNougatContext.class);
  }
}
