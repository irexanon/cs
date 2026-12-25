package black.android.telephony;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BConstructor;
import com.silospace.reflection.annotation.BField;

@BClassName("android.telephony.CellIdentityCdma")
public interface CellIdentityCdma {
    @BConstructor
    CellIdentityCdma _new();

    @BField
    int mBasestationId();

    @BField
    int mNetworkId();

    @BField
    int mSystemId();
}
