package anydb;

import anydb.ui.AnyDbFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class Main
{
    private Main ( )
    {
    }

    public static void main ( String[] args )
    {
        if ( args.length > 0 )
        {
            int exitCode = AnyDbCli.run ( args, System.in, System.out, System.err );
            if ( exitCode != 0 )
            {
                System.exit ( exitCode );
            }
            return;
        }

        SwingUtilities.invokeLater ( ( ) ->
        {
            try
            {
                UIManager.setLookAndFeel ( UIManager.getSystemLookAndFeelClassName ( ) );
            }
            catch ( Exception ignored )
            {
                // Keep Swing's default look and feel if the system one is unavailable.
            }
            new AnyDbFrame ( ).setVisible ( true );
        } );
    }
}
