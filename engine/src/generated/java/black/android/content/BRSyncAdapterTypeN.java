package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSyncAdapterTypeN {
  public static SyncAdapterTypeNStatic getWithException() {
    return CloneReflection.create(SyncAdapterTypeNStatic.class, null, true);
  }

  public static SyncAdapterTypeNStatic get() {
    return CloneReflection.create(SyncAdapterTypeNStatic.class, null, false);
  }

  public static SyncAdapterTypeNContext getWithException(final Object caller) {
    return CloneReflection.create(SyncAdapterTypeNContext.class, caller, true);
  }

  public static SyncAdapterTypeNContext get(final Object caller) {
    return CloneReflection.create(SyncAdapterTypeNContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SyncAdapterTypeNContext.class);
  }
}
