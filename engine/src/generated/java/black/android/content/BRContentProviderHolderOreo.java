package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContentProviderHolderOreo {
  public static ContentProviderHolderOreoStatic getWithException() {
    return CloneReflection.create(ContentProviderHolderOreoStatic.class, null, true);
  }

  public static ContentProviderHolderOreoStatic get() {
    return CloneReflection.create(ContentProviderHolderOreoStatic.class, null, false);
  }

  public static ContentProviderHolderOreoContext getWithException(final Object caller) {
    return CloneReflection.create(ContentProviderHolderOreoContext.class, caller, true);
  }

  public static ContentProviderHolderOreoContext get(final Object caller) {
    return CloneReflection.create(ContentProviderHolderOreoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContentProviderHolderOreoContext.class);
  }
}
