package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISearchManagerStub {
  public static ISearchManagerStubStatic getWithException() {
    return CloneReflection.create(ISearchManagerStubStatic.class, null, true);
  }

  public static ISearchManagerStubStatic get() {
    return CloneReflection.create(ISearchManagerStubStatic.class, null, false);
  }

  public static ISearchManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(ISearchManagerStubContext.class, caller, true);
  }

  public static ISearchManagerStubContext get(final Object caller) {
    return CloneReflection.create(ISearchManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISearchManagerStubContext.class);
  }
}
