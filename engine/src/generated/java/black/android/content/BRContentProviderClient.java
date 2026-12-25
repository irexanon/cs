package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContentProviderClient {
  public static ContentProviderClientStatic getWithException() {
    return CloneReflection.create(ContentProviderClientStatic.class, null, true);
  }

  public static ContentProviderClientStatic get() {
    return CloneReflection.create(ContentProviderClientStatic.class, null, false);
  }

  public static ContentProviderClientContext getWithException(final Object caller) {
    return CloneReflection.create(ContentProviderClientContext.class, caller, true);
  }

  public static ContentProviderClientContext get(final Object caller) {
    return CloneReflection.create(ContentProviderClientContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContentProviderClientContext.class);
  }
}
