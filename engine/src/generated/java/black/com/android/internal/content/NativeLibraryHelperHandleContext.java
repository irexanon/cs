package black.com.android.internal.content;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Boolean;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("com.android.internal.content.NativeLibraryHelper$Handle")
public interface NativeLibraryHelperHandleContext {
  @BFieldSetNotProcess
  void _set_extractNativeLibs(final Object value);

  @BFieldCheckNotProcess
  Field _check_extractNativeLibs();

  @BFieldNotProcess
  Boolean extractNativeLibs();
}
