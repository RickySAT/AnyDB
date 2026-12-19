package anydb.ui;

import anydb.core.CsvToPostgresConverter;
import anydb.core.PostgresToCsvConverter;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class CsvPanel extends JPanel
{
    private static final long serialVersionUID = 1L;

    private final transient CsvToPostgresConverter csvToPostgres = new CsvToPostgresConverter ( );
    private final transient PostgresToCsvConverter postgresToCsv = new PostgresToCsvConverter ( );
    private final JTextField tableName = new JTextField ( "public.imported_data", 20 );
    private final JCheckBox hasHeader = new JCheckBox ( "First row contains column names", true );
    private final JTextArea preview = new JTextArea ( );
    private final JButton directionButton = new JButton ( );
    private final JLabel tableLabel = new JLabel ( "Table:" );
    private String sourceContent;
    private String convertedContent;
    private boolean reverseDirection;

    public CsvPanel ( )
    {
        super ( new BorderLayout ( 8, 8 ) );
        setBorder ( BorderFactory.createEmptyBorder ( 10, 10, 10, 10 ) );

        JPanel controls = new JPanel ( new FlowLayout ( FlowLayout.LEFT ) );
        JButton openButton = new JButton ( "Open source..." );
        JButton convertButton = new JButton ( "Convert" );
        JButton saveButton = new JButton ( "Save result..." );
        controls.add ( openButton );
        controls.add ( directionButton );
        controls.add ( tableLabel );
        controls.add ( tableName );
        controls.add ( hasHeader );
        controls.add ( convertButton );
        controls.add ( saveButton );

        preview.setEditable ( false );
        preview.setFont ( new java.awt.Font ( java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12 ) );
        add ( controls, BorderLayout.NORTH );
        add ( new JScrollPane ( preview ), BorderLayout.CENTER );
        updateDirection ( );

        openButton.addActionListener ( event -> openSource ( ) );
        directionButton.addActionListener ( event -> toggleDirection ( ) );
        convertButton.addActionListener ( event -> convert ( ) );
        saveButton.addActionListener ( event -> saveResult ( ) );
    }

    private void toggleDirection ( )
    {
        reverseDirection = !reverseDirection;
        sourceContent = null;
        convertedContent = null;
        updateDirection ( );
        preview.setText ( reverseDirection
                ? "Open a PostgreSQL SQL script containing INSERT statements with explicit column lists."
                : "Open a CSV file, choose a table name, then convert to a reviewable PostgreSQL .sql script." );
    }

    private void updateDirection ( )
    {
        directionButton.setText ( reverseDirection
                ? "Direction: PostgreSQL SQL → CSV"
                : "Direction: CSV → PostgreSQL SQL" );
        tableLabel.setVisible ( !reverseDirection );
        tableName.setVisible ( !reverseDirection );
        hasHeader.setVisible ( !reverseDirection );
        revalidate ( );
    }

    private void openSource ( )
    {
        JFileChooser chooser = new JFileChooser ( );
        chooser.setFileFilter ( reverseDirection
                ? new FileNameExtensionFilter ( "SQL files", "sql", "txt" )
                : new FileNameExtensionFilter ( "CSV files", "csv", "txt" ) );
        if ( chooser.showOpenDialog ( this ) != JFileChooser.APPROVE_OPTION )
        {
            return;
        }
        try
        {
            Path path = chooser.getSelectedFile ( ).toPath ( );
            sourceContent = Files.readString ( path, StandardCharsets.UTF_8 );
            convertedContent = null;
            preview.setText ( "Loaded: " + path.getFileName ( ) + "\nClick Convert to create the result." );
        }
        catch ( Exception exception )
        {
            showError ( "Could not read source file: " + exception.getMessage ( ) );
        }
    }

    private void convert ( )
    {
        if ( sourceContent == null )
        {
            showError ( "Open a source file first." );
            return;
        }
        try
        {
            convertedContent = reverseDirection
                    ? postgresToCsv.convert ( sourceContent )
                    : csvToPostgres.convert ( sourceContent, tableName.getText ( ), hasHeader.isSelected ( ) );
            preview.setText ( convertedContent );
            preview.setCaretPosition ( 0 );
        }
        catch ( IllegalArgumentException exception )
        {
            showError ( exception.getMessage ( ) );
        }
    }

    private void saveResult ( )
    {
        if ( convertedContent == null || convertedContent.isBlank ( ) )
        {
            showError ( "Convert the source before saving." );
            return;
        }
        JFileChooser chooser = new JFileChooser ( );
        chooser.setSelectedFile ( new java.io.File ( reverseDirection ? "export_from_postgres.csv" : "import_to_postgres.sql" ) );
        chooser.setFileFilter ( reverseDirection
                ? new FileNameExtensionFilter ( "CSV files", "csv" )
                : new FileNameExtensionFilter ( "SQL files", "sql" ) );
        if ( chooser.showSaveDialog ( this ) != JFileChooser.APPROVE_OPTION )
        {
            return;
        }
        try
        {
            Path path = chooser.getSelectedFile ( ).toPath ( );
            Files.writeString ( path, convertedContent, StandardCharsets.UTF_8 );
            JOptionPane.showMessageDialog ( this, "Result saved to:\n" + path,
                    "Saved", JOptionPane.INFORMATION_MESSAGE );
        }
        catch ( Exception exception )
        {
            showError ( "Could not save result: " + exception.getMessage ( ) );
        }
    }

    private void showError ( String message )
    {
        JOptionPane.showMessageDialog ( this, message, "AnyDB", JOptionPane.ERROR_MESSAGE );
    }
}
