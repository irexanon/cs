package black.android.media;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAudioServiceStub {
  public static IAudioServiceStubStatic getWithException() {
    return CloneReflection.create(IAudioServiceStubStatic.class, null, true);
  }

  public static IAudioServiceStubStatic get() {
    return CloneReflection.create(IAudioServiceStubStatic.class, null, false);
  }

  public static IAudioServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IAudioServiceStubContext.class, caller, true);
  }

  public static IAudioServiceStubContext get(final Object caller) {
    return CloneReflection.create(IAudioServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAudioServiceStubContext.class);
  }
}
