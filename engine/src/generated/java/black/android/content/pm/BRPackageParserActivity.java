package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserActivity {
  public static PackageParserActivityStatic getWithException() {
    return CloneReflection.create(PackageParserActivityStatic.class, null, true);
  }

  public static PackageParserActivityStatic get() {
    return CloneReflection.create(PackageParserActivityStatic.class, null, false);
  }

  public static PackageParserActivityContext getWithException(final Object caller) {
    return CloneReflection.create(PackageParserActivityContext.class, caller, true);
  }

  public static PackageParserActivityContext get(final Object caller) {
    return CloneReflection.create(PackageParserActivityContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserActivityContext.class);
  }
}
