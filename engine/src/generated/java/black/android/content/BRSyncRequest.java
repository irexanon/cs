package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSyncRequest {
  public static SyncRequestStatic getWithException() {
    return CloneReflection.create(SyncRequestStatic.class, null, true);
  }

  public static SyncRequestStatic get() {
    return CloneReflection.create(SyncRequestStatic.class, null, false);
  }

  public static SyncRequestContext getWithException(final Object caller) {
    return CloneReflection.create(SyncRequestContext.class, caller, true);
  }

  public static SyncRequestContext get(final Object caller) {
    return CloneReflection.create(SyncRequestContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SyncRequestContext.class);
  }
}
