package black.android.nfc;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRINfcAdapter {
  public static INfcAdapterStatic getWithException() {
    return CloneReflection.create(INfcAdapterStatic.class, null, true);
  }

  public static INfcAdapterStatic get() {
    return CloneReflection.create(INfcAdapterStatic.class, null, false);
  }

  public static INfcAdapterContext getWithException(final Object caller) {
    return CloneReflection.create(INfcAdapterContext.class, caller, true);
  }

  public static INfcAdapterContext get(final Object caller) {
    return CloneReflection.create(INfcAdapterContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(INfcAdapterContext.class);
  }
}
