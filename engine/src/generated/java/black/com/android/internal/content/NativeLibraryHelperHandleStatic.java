package black.com.android.internal.content;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.io.File;
import java.lang.Object;
import java.lang.reflect.Method;

@BClassNameNotProcess("com.android.internal.content.NativeLibraryHelper$Handle")
public interface NativeLibraryHelperHandleStatic {
  @BMethodCheckNotProcess
  Method _check_create(File File0);

  Object create(File File0);
}
