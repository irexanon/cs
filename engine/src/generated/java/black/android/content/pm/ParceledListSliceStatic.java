package black.android.content.pm;

import android.os.Parcelable;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BConstructorNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.util.List;

@BClassNameNotProcess("android.content.pm.ParceledListSlice")
public interface ParceledListSliceStatic {
  @BFieldSetNotProcess
  void _set_CREATOR(final Object value);

  @BFieldCheckNotProcess
  Field _check_CREATOR();

  @BFieldNotProcess
  Parcelable.Creator CREATOR();

  @BConstructorNotProcess
  Object _new();

  @BConstructorNotProcess
  Object _new(List<?> List0);
}
