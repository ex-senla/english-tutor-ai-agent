package com.hydroyura.eta.generator.application.view;

import java.util.List;
import lombok.Value;

@Value
public class DictionarySectionView {

    String statusLabel;

    int count;

    List<DictionaryPosGroupView> posGroups;
}
