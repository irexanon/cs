package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSyncAdapterType {
  public static SyncAdapterTypeStatic getWithException() {
    return CloneReflection.create(SyncAdapterTypeStatic.class, null, true);
  }

  public static SyncAdapterTypeStatic get() {
    return CloneReflection.create(SyncAdapterTypeStatic.class, null, false);
  }

  public static SyncAdapterTypeContext getWithException(final Object caller) {
    return CloneReflection.create(SyncAdapterTypeContext.class, caller, true);
  }

  public static SyncAdapterTypeContext get(final Object caller) {
    return CloneReflection.create(SyncAdapterTypeContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SyncAdapterTypeContext.class);
  }
}
