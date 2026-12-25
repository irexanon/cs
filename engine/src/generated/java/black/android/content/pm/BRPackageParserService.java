package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserService {
  public static PackageParserServiceStatic getWithException() {
    return CloneReflection.create(PackageParserServiceStatic.class, null, true);
  }

  public static PackageParserServiceStatic get() {
    return CloneReflection.create(PackageParserServiceStatic.class, null, false);
  }

  public static PackageParserServiceContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserServiceContext.class, caller, true);
  }

  public static PackageParserServiceContext get(final Object caller) {
    return CloneReflection.create(PackageParserServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserServiceContext.class);
  }
}
