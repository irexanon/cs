package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRGpsStatusL {
  public static GpsStatusLStatic getWithException() {
    return CloneReflection.create(GpsStatusLStatic.class, null, true);
  }

  public static GpsStatusLStatic get() {
    return CloneReflection.create(GpsStatusLStatic.class, null, false);
  }

  public static GpsStatusLContext getWithException(final Object caller) {
    return CloneReflection.create(GpsStatusLContext.class, caller, true);
  }

  public static GpsStatusLContext get(final Object caller) {
    return CloneReflection.create(GpsStatusLContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(GpsStatusLContext.class);
  }
}
