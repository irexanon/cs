package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserProvider {
  public static PackageParserProviderStatic getWithException() {
    return CloneReflection.create(PackageParserProviderStatic.class, null, true);
  }

  public static PackageParserProviderStatic get() {
    return CloneReflection.create(PackageParserProviderStatic.class, null, false);
  }

  public static PackageParserProviderContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserProviderContext.class, caller, true);
  }

  public static PackageParserProviderContext get(final Object caller) {
    return CloneReflection.create(PackageParserProviderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserProviderContext.class);
  }
}
