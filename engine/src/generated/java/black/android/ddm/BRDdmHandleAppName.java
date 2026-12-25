package black.android.ddm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRDdmHandleAppName {
  public static DdmHandleAppNameStatic getWithException() {
    return CloneReflection.create(DdmHandleAppNameStatic.class, null, true);
  }

  public static DdmHandleAppNameStatic get() {
    return CloneReflection.create(DdmHandleAppNameStatic.class, null, false);
  }

  public static DdmHandleAppNameContext getWithException(final Object caller) {
    return CloneReflection.create(DdmHandleAppNameContext.class, caller, true);
  }

  public static DdmHandleAppNameContext get(final Object caller) {
    return CloneReflection.create(DdmHandleAppNameContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(DdmHandleAppNameContext.class);
  }
}
