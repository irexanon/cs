package black.android.service.persistentdata;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIPersistentDataBlockServiceStub {
  public static IPersistentDataBlockServiceStubStatic getWithException() {
    return CloneReflection.create(IPersistentDataBlockServiceStubStatic.class, null, true);
  }

  public static IPersistentDataBlockServiceStubStatic get() {
    return CloneReflection.create(IPersistentDataBlockServiceStubStatic.class, null, false);
  }

  public static IPersistentDataBlockServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IPersistentDataBlockServiceStubContext.class, caller, true);
  }

  public static IPersistentDataBlockServiceStubContext get(final Object caller) {
    return CloneReflection.create(IPersistentDataBlockServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IPersistentDataBlockServiceStubContext.class);
  }
}
