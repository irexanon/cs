package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRRenderScript {
  public static RenderScriptStatic getWithException() {
    return CloneReflection.create(RenderScriptStatic.class, null, true);
  }

  public static RenderScriptStatic get() {
    return CloneReflection.create(RenderScriptStatic.class, null, false);
  }

  public static RenderScriptContext getWithException(final Object caller) {
    return CloneReflection.create(RenderScriptContext.class, caller, true);
  }

  public static RenderScriptContext get(final Object caller) {
    return CloneReflection.create(RenderScriptContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RenderScriptContext.class);
  }
}
