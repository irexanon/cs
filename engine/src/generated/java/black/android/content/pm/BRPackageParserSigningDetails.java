package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserSigningDetails {
  public static PackageParserSigningDetailsStatic getWithException() {
    return CloneReflection.create(PackageParserSigningDetailsStatic.class, null, true);
  }

  public static PackageParserSigningDetailsStatic get() {
    return CloneReflection.create(PackageParserSigningDetailsStatic.class, null, false);
  }

  public static PackageParserSigningDetailsContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserSigningDetailsContext.class, caller, true);
  }

  public static PackageParserSigningDetailsContext get(final Object caller) {
    return CloneReflection.create(PackageParserSigningDetailsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserSigningDetailsContext.class);
  }
}
