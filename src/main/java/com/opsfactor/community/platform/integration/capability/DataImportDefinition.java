package com.opsfactor.community.platform.integration.capability;

import java.io.InputStream;
import java.util.Locale;

/** Optional write capability for data models that already accept file imports. */
public interface DataImportDefinition<S> extends DataOperationDefinition<S>,
        DataImportCapability<S, DataImportDefinition.InputFile, Void> {

    /** Parses and persists the uploaded stream using the established domain service. */
    void readAndSave(S selection, InputStream input, String fileName, String requestedBy) throws Exception;

    /** Importadores que leem nomes podem usar o idioma capturado no envio. */
    default void readAndSave(S selection, InputStream input, String fileName, String requestedBy, Locale locale) throws Exception {

        readAndSave(selection, input, fileName, requestedBy);

    }

    record InputFile(InputStream input, String filename, String requestedBy, Locale locale) {
        public InputFile(InputStream input, String filename, String requestedBy) {
            this(input, filename, requestedBy, null);
        }
    }

    @Override
    default Void importData(S selection, InputFile input) throws Exception {

        readAndSave(selection, input.input(), input.filename(), input.requestedBy(), input.locale());
        return null;

    }

}
