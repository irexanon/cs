package black.android.os;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.os.Parcel")
public interface ParcelStatic {
  @BFieldSetNotProcess
  void _set_VAL_PARCELABLE(final Object value);

  @BFieldCheckNotProcess
  Field _check_VAL_PARCELABLE();

  @BFieldNotProcess
  Integer VAL_PARCELABLE();

  @BFieldSetNotProcess
  void _set_VAL_PARCELABLEARRAY(final Object value);

  @BFieldCheckNotProcess
  Field _check_VAL_PARCELABLEARRAY();

  @BFieldNotProcess
  Integer VAL_PARCELABLEARRAY();
}
