package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContentResolver {
  public static ContentResolverStatic getWithException() {
    return CloneReflection.create(ContentResolverStatic.class, null, true);
  }

  public static ContentResolverStatic get() {
    return CloneReflection.create(ContentResolverStatic.class, null, false);
  }

  public static ContentResolverContext getWithException(final Object caller) {
    return CloneReflection.create(ContentResolverContext.class, caller, true);
  }

  public static ContentResolverContext get(final Object caller) {
    return CloneReflection.create(ContentResolverContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContentResolverContext.class);
  }
}
