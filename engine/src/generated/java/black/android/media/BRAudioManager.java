package black.android.media;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRAudioManager {
  public static AudioManagerStatic getWithException() {
    return CloneReflection.create(AudioManagerStatic.class, null, true);
  }

  public static AudioManagerStatic get() {
    return CloneReflection.create(AudioManagerStatic.class, null, false);
  }

  public static AudioManagerContext getWithException(final Object caller) {
    return CloneReflection.create(AudioManagerContext.class, caller, true);
  }

  public static AudioManagerContext get(final Object caller) {
    return CloneReflection.create(AudioManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(AudioManagerContext.class);
  }
}
