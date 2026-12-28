package black.android.content.res;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRAssetManager {
  public static AssetManagerStatic getWithException() {
    return CloneReflection.create(AssetManagerStatic.class, null, true);
  }

  public static AssetManagerStatic get() {
    return CloneReflection.create(AssetManagerStatic.class, null, false);
  }

  public static AssetManagerContext getWithException(final Object caller) {
    return CloneReflection.create(AssetManagerContext.class, caller, true);
  }

  public static AssetManagerContext get(final Object caller) {
    return CloneReflection.create(AssetManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(AssetManagerContext.class);
  }
}
