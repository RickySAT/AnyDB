package anydb.ui;

import anydb.core.ConversionResult;
import anydb.core.MySqlToPostgresConverter;
import anydb.core.PostgresToMySqlConverter;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class MySqlPanel extends JPanel
{
    private static final long serialVersionUID = 1L;

    private final transient MySqlToPostgresConverter mysqlToPostgres = new MySqlToPostgresConverter ( );
    private final transient PostgresToMySqlConverter postgresToMysql = new PostgresToMySqlConverter ( );
    private final JTextArea source = new JTextArea ( );
    private final JTextArea result = new JTextArea ( );
    private final JButton directionButton = new JButton ( );
    private String convertedSql;
    private boolean reverseDirection;

    public MySqlPanel ( )
    {
        super ( new BorderLayout ( 8, 8 ) );
        setBorder ( BorderFactory.createEmptyBorder ( 10, 10, 10, 10 ) );

        JPanel controls = new JPanel ( new FlowLayout ( FlowLayout.LEFT ) );
        JButton openButton = new JButton ( "Open SQL..." );
        JButton convertButton = new JButton ( "Convert best-effort" );
        JButton saveButton = new JButton ( "Save result..." );
        controls.add ( openButton );
        controls.add ( directionButton );
        controls.add ( convertButton );
        controls.add ( saveButton );

        source.setFont ( new Font ( Font.MONOSPACED, Font.PLAIN, 12 ) );
        result.setFont ( new Font ( Font.MONOSPACED, Font.PLAIN, 12 ) );
        result.setEditable ( false );
        updateDirection ( );

        JSplitPane split = new JSplitPane ( JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane ( source ), new JScrollPane ( result ) );
        split.setResizeWeight ( 0.5 );
        split.setBorder ( null );
        add ( controls, BorderLayout.NORTH );
        add ( split, BorderLayout.CENTER );

        openButton.addActionListener ( event -> openSql ( ) );
        directionButton.addActionListener ( event -> toggleDirection ( ) );
        convertButton.addActionListener ( event -> convertSql ( ) );
        saveButton.addActionListener ( event -> saveSql ( ) );
    }

    private void toggleDirection ( )
    {
        reverseDirection = !reverseDirection;
        convertedSql = null;
        updateDirection ( );
        source.setText ( "" );
        result.setText ( "" );
    }

    private void updateDirection ( )
    {
        directionButton.setText ( reverseDirection
                ? "Direction: PostgreSQL → MySQL"
                : "Direction: MySQL → PostgreSQL" );
        source.setToolTipText ( reverseDirection
                ? "Paste PostgreSQL SQL here."
                : "Paste MySQL SQL here." );
        result.setText ( reverseDirection
                ? "Converted MySQL-oriented SQL will appear here. Review warnings and output before use."
                : "Converted PostgreSQL-oriented SQL will appear here. Review warnings and output before use." );
    }

    private void openSql ( )
    {
        JFileChooser chooser = new JFileChooser ( );
        chooser.setFileFilter ( new FileNameExtensionFilter ( "SQL files", "sql", "txt" ) );
        if ( chooser.showOpenDialog ( this ) != JFileChooser.APPROVE_OPTION )
        {
            return;
        }
        try
        {
            source.setText ( Files.readString ( chooser.getSelectedFile ( ).toPath ( ), StandardCharsets.UTF_8 ) );
            convertedSql = null;
        }
        catch ( Exception exception )
        {
            showError ( "Could not read SQL file: " + exception.getMessage ( ) );
        }
    }

    private void convertSql ( )
    {
        try
        {
            ConversionResult converted = reverseDirection
                    ? postgresToMysql.convert ( source.getText ( ) )
                    : mysqlToPostgres.convert ( source.getText ( ) );
            convertedSql = converted.formatForPreview ( );
            result.setText ( convertedSql );
            result.setCaretPosition ( 0 );
        }
        catch ( IllegalArgumentException exception )
        {
            showError ( exception.getMessage ( ) );
        }
    }

    private void saveSql ( )
    {
        if ( convertedSql == null || convertedSql.isBlank ( ) )
        {
            showError ( "Convert SQL before saving." );
            return;
        }
        JFileChooser chooser = new JFileChooser ( );
        chooser.setSelectedFile ( new java.io.File ( reverseDirection ? "converted_mysql.sql" : "converted_postgres.sql" ) );
        chooser.setFileFilter ( new FileNameExtensionFilter ( "SQL files", "sql" ) );
        if ( chooser.showSaveDialog ( this ) != JFileChooser.APPROVE_OPTION )
        {
            return;
        }
        try
        {
            Path path = chooser.getSelectedFile ( ).toPath ( );
            Files.writeString ( path, convertedSql, StandardCharsets.UTF_8 );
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
