package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCellInfoCdma {
  public static CellInfoCdmaStatic getWithException() {
    return CloneReflection.create(CellInfoCdmaStatic.class, null, true);
  }

  public static CellInfoCdmaStatic get() {
    return CloneReflection.create(CellInfoCdmaStatic.class, null, false);
  }

  public static CellInfoCdmaContext getWithException(final Object caller) {
    return CloneReflection.create(CellInfoCdmaContext.class, caller, true);
  }

  public static CellInfoCdmaContext get(final Object caller) {
    return CloneReflection.create(CellInfoCdmaContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CellInfoCdmaContext.class);
  }
}
