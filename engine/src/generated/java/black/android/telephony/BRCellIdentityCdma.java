package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCellIdentityCdma {
  public static CellIdentityCdmaStatic getWithException() {
    return CloneReflection.create(CellIdentityCdmaStatic.class, null, true);
  }

  public static CellIdentityCdmaStatic get() {
    return CloneReflection.create(CellIdentityCdmaStatic.class, null, false);
  }

  public static CellIdentityCdmaContext getWithException(final Object caller) {
    return CloneReflection.create(CellIdentityCdmaContext.class, caller, true);
  }

  public static CellIdentityCdmaContext get(final Object caller) {
    return CloneReflection.create(CellIdentityCdmaContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CellIdentityCdmaContext.class);
  }
}
