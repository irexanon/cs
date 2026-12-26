package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRClientTransactionHandler {
  public static ClientTransactionHandlerStatic getWithException() {
    return CloneReflection.create(ClientTransactionHandlerStatic.class, null, true);
  }

  public static ClientTransactionHandlerStatic get() {
    return CloneReflection.create(ClientTransactionHandlerStatic.class, null, false);
  }

  public static ClientTransactionHandlerContext getWithException(final Object caller) {
    return CloneReflection.create(ClientTransactionHandlerContext.class, caller, true);
  }

  public static ClientTransactionHandlerContext get(final Object caller) {
    return CloneReflection.create(ClientTransactionHandlerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ClientTransactionHandlerContext.class);
  }
}
