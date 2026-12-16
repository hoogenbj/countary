package hoogenbj.countary.util.ofx2;

import hoogenbj.countary.util.ParsedStatement;

import java.util.Objects;

public class TransactionLine extends ParsedStatement.Line {

    public String getFitid() {
        return getBankTransactionId();
    }

    public void setFitid(String fitid) {
        setBankTransactionId(fitid);
    }

    /**
     * The hash stored with OFX2 transactions imported before {@link #duplicateKey()} was introduced.
     */
    @Override
    public int hashCode() {
        return Objects.hash(getFitid());
    }
}
