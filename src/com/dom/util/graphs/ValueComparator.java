package com.dom.util.graphs;

import com.dom.util.KeyValuePair;
import java.util.Comparator;

/** Descending values with a stable name tie-break, retaining equally active series. */
public final class ValueComparator implements Comparator<KeyValuePair<String,Long>> {
    @Override public int compare(KeyValuePair<String,Long> first,KeyValuePair<String,Long> second) {
        int result=Long.compare(second.getValue(),first.getValue());
        return result==0 ? first.getKey().compareTo(second.getKey()) : result;
    }
}
