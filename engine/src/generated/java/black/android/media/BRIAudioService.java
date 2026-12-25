package black.android.media;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAudioService {
  public static IAudioServiceStatic getWithException() {
    return CloneReflection.create(IAudioServiceStatic.class, null, true);
  }

  public static IAudioServiceStatic get() {
    return CloneReflection.create(IAudioServiceStatic.class, null, false);
  }

  public static IAudioServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IAudioServiceContext.class, caller, true);
  }

  public static IAudioServiceContext get(final Object caller) {
    return CloneReflection.create(IAudioServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAudioServiceContext.class);
  }
}
