package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPackageParserLollipop22 {
  public static PackageParserLollipop22Static getWithException() {
    return CloneReflection.create(PackageParserLollipop22Static.class, null, true);
  }

  public static PackageParserLollipop22Static get() {
    return CloneReflection.create(PackageParserLollipop22Static.class, null, false);
  }

  public static PackageParserLollipop22Context getWithException(final Object caller) {
    return CloneReflection.create(PackageParserLollipop22Context.class, caller, true);
  }

  public static PackageParserLollipop22Context get(final Object caller) {
    return CloneReflection.create(PackageParserLollipop22Context.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PackageParserLollipop22Context.class);
  }
}
