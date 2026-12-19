package anydb.ui;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;

public final class AnyDbFrame extends JFrame
{
    private static final long serialVersionUID = 1L;

    public AnyDbFrame ( )
    {
        super ( "AnyDB — database converters" );
        setDefaultCloseOperation ( WindowConstants.EXIT_ON_CLOSE );
        setMinimumSize ( new Dimension ( 800, 520 ) );
        setSize ( 1100, 700 );
        setLocationRelativeTo ( null );

        JTabbedPane tabs = new JTabbedPane ( );
        tabs.addTab ( "CSV ↔ PostgreSQL", new CsvPanel ( ) );
        tabs.addTab ( "MySQL ↔ PostgreSQL", new MySqlPanel ( ) );
        tabs.addTab ( "Utilities", new UtilitiesPanel ( ) );

        JLabel modeStatus = new JLabel ( );
        modeStatus.setBorder ( javax.swing.BorderFactory.createEmptyBorder ( 5, 10, 5, 10 ) );
        JPanel root = new JPanel ( new BorderLayout ( ) );
        root.add ( tabs, BorderLayout.CENTER );
        root.add ( modeStatus, BorderLayout.SOUTH );
        setContentPane ( root );
        new VimNavigation ( this, tabs, modeStatus );
    }
}
