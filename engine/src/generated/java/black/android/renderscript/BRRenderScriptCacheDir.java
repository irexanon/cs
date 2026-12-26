package black.android.renderscript;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRRenderScriptCacheDir {
  public static RenderScriptCacheDirStatic getWithException() {
    return CloneReflection.create(RenderScriptCacheDirStatic.class, null, true);
  }

  public static RenderScriptCacheDirStatic get() {
    return CloneReflection.create(RenderScriptCacheDirStatic.class, null, false);
  }

  public static RenderScriptCacheDirContext getWithException(final Object caller) {
    return CloneReflection.create(RenderScriptCacheDirContext.class, caller, true);
  }

  public static RenderScriptCacheDirContext get(final Object caller) {
    return CloneReflection.create(RenderScriptCacheDirContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RenderScriptCacheDirContext.class);
  }
}
