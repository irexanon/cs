package black.android.os.storage;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIStorageManagerStub {
  public static IStorageManagerStubStatic getWithException() {
    return CloneReflection.create(IStorageManagerStubStatic.class, null, true);
  }

  public static IStorageManagerStubStatic get() {
    return CloneReflection.create(IStorageManagerStubStatic.class, null, false);
  }

  public static IStorageManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IStorageManagerStubContext.class, caller, true);
  }

  public static IStorageManagerStubContext get(final Object caller) {
    return CloneReflection.create(IStorageManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IStorageManagerStubContext.class);
  }
}
