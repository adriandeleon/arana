module app.arana {
    requires static org.jspecify;
    requires java.logging;
    requires java.net.http;
    requires java.desktop; // ImageIO, for the -Darana.tour screenshots only
    requires javafx.controls;
    requires atlantafx.base;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.material2;
    requires com.fasterxml.jackson.databind;
    requires com.editora.http;
    requires org.fxmisc.richtext;
    requires org.fxmisc.flowless;

    exports app.arana;
    exports app.arana.config;
    exports app.arana.doc;
    exports app.arana.report;
    exports app.arana.run;
    exports app.arana.ui;
    exports app.arana.update;

    opens app.arana.run to
            com.fasterxml.jackson.databind;
}
