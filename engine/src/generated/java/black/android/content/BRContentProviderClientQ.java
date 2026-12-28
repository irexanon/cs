package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContentProviderClientQ {
  public static ContentProviderClientQStatic getWithException() {
    return CloneReflection.create(ContentProviderClientQStatic.class, null, true);
  }

  public static ContentProviderClientQStatic get() {
    return CloneReflection.create(ContentProviderClientQStatic.class, null, false);
  }

  public static ContentProviderClientQContext getWithException(final Object caller) {
    return CloneReflection.create(ContentProviderClientQContext.class, caller, true);
  }

  public static ContentProviderClientQContext get(final Object caller) {
    return CloneReflection.create(ContentProviderClientQContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContentProviderClientQContext.class);
  }
}
