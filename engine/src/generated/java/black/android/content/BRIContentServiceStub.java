package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIContentServiceStub {
  public static IContentServiceStubStatic getWithException() {
    return CloneReflection.create(IContentServiceStubStatic.class, null, true);
  }

  public static IContentServiceStubStatic get() {
    return CloneReflection.create(IContentServiceStubStatic.class, null, false);
  }

  public static IContentServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IContentServiceStubContext.class, caller, true);
  }

  public static IContentServiceStubContext get(final Object caller) {
    return CloneReflection.create(IContentServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IContentServiceStubContext.class);
  }
}
