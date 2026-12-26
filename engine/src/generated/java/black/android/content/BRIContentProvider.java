package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIContentProvider {
  public static IContentProviderStatic getWithException() {
    return CloneReflection.create(IContentProviderStatic.class, null, true);
  }

  public static IContentProviderStatic get() {
    return CloneReflection.create(IContentProviderStatic.class, null, false);
  }

  public static IContentProviderContext getWithException(final Object caller) {
    return CloneReflection.create(IContentProviderContext.class, caller, true);
  }

  public static IContentProviderContext get(final Object caller) {
    return CloneReflection.create(IContentProviderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IContentProviderContext.class);
  }
}
