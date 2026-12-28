package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParser {
  public static PackageParserStatic getWithException() {
    return CloneReflection.create(PackageParserStatic.class, null, true);
  }

  public static PackageParserStatic get() {
    return CloneReflection.create(PackageParserStatic.class, null, false);
  }

  public static PackageParserContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserContext.class, caller, true);
  }

  public static PackageParserContext get(final Object caller) {
    return CloneReflection.create(PackageParserContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserContext.class);
  }
}
