package anydb.ui;

import anydb.util.PostgresUtilities;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

public final class UtilitiesPanel extends JPanel
{
    private static final long serialVersionUID = 1L;

    private final JTextField identifierInput = new JTextField ( "order details", 22 );
    private final JTextField identifierOutput = new JTextField ( );

    public UtilitiesPanel ( )
    {
        super ( new GridBagLayout ( ) );
        setBorder ( BorderFactory.createEmptyBorder ( 18, 18, 18, 18 ) );
        identifierOutput.setEditable ( false );

        GridBagConstraints constraints = new GridBagConstraints ( );
        constraints.insets = new Insets ( 5, 5, 5, 5 );
        constraints.anchor = GridBagConstraints.WEST;
        constraints.fill = GridBagConstraints.HORIZONTAL;

        addRow ( constraints, 0, "SQL identifier", identifierInput );
        JButton quoteIdentifier = new JButton ( "Quote identifier" );
        addRow ( constraints, 1, "", quoteIdentifier );
        addRow ( constraints, 2, "Quoted identifier", identifierOutput );
        quoteIdentifier.addActionListener ( event -> quoteIdentifier ( ) );
    }

    private void addRow ( GridBagConstraints constraints, int row, String label, java.awt.Component component )
    {
        constraints.gridwidth = 1;
        constraints.weightx = 0;
        constraints.gridx = 0;
        constraints.gridy = row;
        add ( new JLabel ( label ), constraints );
        constraints.gridx = 1;
        constraints.weightx = 1;
        add ( component, constraints );
    }

    private void quoteIdentifier ( )
    {
        try
        {
            identifierOutput.setText ( PostgresUtilities.quoteIdentifier ( identifierInput.getText ( ) ) );
        }
        catch ( IllegalArgumentException exception )
        {
            JOptionPane.showMessageDialog ( this, exception.getMessage ( ), "AnyDB", JOptionPane.ERROR_MESSAGE );
        }
    }
}
