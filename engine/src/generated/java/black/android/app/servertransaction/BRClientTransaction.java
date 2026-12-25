package black.android.app.servertransaction;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRClientTransaction {
  public static ClientTransactionStatic getWithException() {
    return CloneReflection.create(ClientTransactionStatic.class, null, true);
  }

  public static ClientTransactionStatic get() {
    return CloneReflection.create(ClientTransactionStatic.class, null, false);
  }

  public static ClientTransactionContext getWithException(final Object caller) {
    return CloneReflection.create(ClientTransactionContext.class, caller, true);
  }

  public static ClientTransactionContext get(final Object caller) {
    return CloneReflection.create(ClientTransactionContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ClientTransactionContext.class);
  }
}
