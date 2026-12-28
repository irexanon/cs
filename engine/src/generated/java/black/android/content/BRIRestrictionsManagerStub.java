package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIRestrictionsManagerStub {
  public static IRestrictionsManagerStubStatic getWithException() {
    return CloneReflection.create(IRestrictionsManagerStubStatic.class, null, true);
  }

  public static IRestrictionsManagerStubStatic get() {
    return CloneReflection.create(IRestrictionsManagerStubStatic.class, null, false);
  }

  public static IRestrictionsManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IRestrictionsManagerStubContext.class, caller, true);
  }

  public static IRestrictionsManagerStubContext get(final Object caller) {
    return CloneReflection.create(IRestrictionsManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IRestrictionsManagerStubContext.class);
  }
}
