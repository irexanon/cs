package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContentProviderNative {
  public static ContentProviderNativeStatic getWithException() {
    return CloneReflection.create(ContentProviderNativeStatic.class, null, true);
  }

  public static ContentProviderNativeStatic get() {
    return CloneReflection.create(ContentProviderNativeStatic.class, null, false);
  }

  public static ContentProviderNativeContext getWithException(final Object caller) {
    return CloneReflection.create(ContentProviderNativeContext.class, caller, true);
  }

  public static ContentProviderNativeContext get(final Object caller) {
    return CloneReflection.create(ContentProviderNativeContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContentProviderNativeContext.class);
  }
}
