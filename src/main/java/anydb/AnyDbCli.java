package anydb;

import anydb.core.ConversionResult;
import anydb.core.CsvToPostgresConverter;
import anydb.core.MySqlToPostgresConverter;
import anydb.core.PostgresToCsvConverter;
import anydb.core.PostgresToMySqlConverter;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class AnyDbCli
{
    private AnyDbCli ( )
    {
    }

    public static int run ( String[] args, InputStream input, PrintStream output, PrintStream error )
    {
        try
        {
            Options options = parseOptions ( args );
            if ( options.help )
            {
                output.print ( usage ( ) );
                return 0;
            }
            if ( options.mode == null )
            {
                throw new IllegalArgumentException ( "Choose one conversion option." );
            }
            if ( options.noHeader && options.mode != Mode.CSV_TO_POSTGRES )
            {
                throw new IllegalArgumentException ( "--no-header is only valid with --csv-to-postgres." );
            }
            if ( options.mode == Mode.CSV_TO_POSTGRES && options.table == null )
            {
                throw new IllegalArgumentException ( "--table is required with --csv-to-postgres." );
            }
            if ( options.table != null && options.mode != Mode.CSV_TO_POSTGRES )
            {
                throw new IllegalArgumentException ( "--table is only valid with --csv-to-postgres." );
            }

            String source = readInput ( options.input, input );
            String converted = convert ( options, source, error );
            writeOutput ( options.output, converted, output );
            return 0;
        }
        catch ( IllegalArgumentException | IOException exception )
        {
            error.println ( "anydb: " + exception.getMessage ( ) );
            error.println ( "Try 'anydb --help' for usage." );
            return 2;
        }
    }

    private static Options parseOptions ( String[] args )
    {
        Options options = new Options ( );
        for ( int index = 0; index < args.length; index++ )
        {
            String argument = args[index];
            switch ( argument )
            {
                case "-h":
                case "--help":
                    options.help = true;
                    break;
                case "--csv-to-postgres":
                    options.setMode ( Mode.CSV_TO_POSTGRES );
                    break;
                case "--postgres-to-csv":
                    options.setMode ( Mode.POSTGRES_TO_CSV );
                    break;
                case "--mysql-to-postgres":
                    options.setMode ( Mode.MYSQL_TO_POSTGRES );
                    break;
                case "--postgres-to-mysql":
                    options.setMode ( Mode.POSTGRES_TO_MYSQL );
                    break;
                case "--no-header":
                    options.noHeader = true;
                    break;
                case "-i":
                case "--input":
                    options.input = requireValue ( args, ++index, argument );
                    break;
                case "-o":
                case "--output":
                    options.output = requireValue ( args, ++index, argument );
                    break;
                case "--table":
                    options.table = requireValue ( args, ++index, argument );
                    break;
                default:
                    throw new IllegalArgumentException ( "Unknown option: " + argument );
            }
        }
        return options;
    }

    private static String requireValue ( String[] args, int index, String option )
    {
        if ( index >= args.length || args[index].startsWith ( "--" ) )
        {
            throw new IllegalArgumentException ( "Expected a value after " + option + "." );
        }
        return args[index];
    }

    private static String readInput ( String inputPath, InputStream input ) throws IOException
    {
        if ( "-".equals ( inputPath ) )
        {
            return new String ( input.readAllBytes ( ), StandardCharsets.UTF_8 );
        }
        return Files.readString ( Path.of ( inputPath ), StandardCharsets.UTF_8 );
    }

    private static String convert ( Options options, String source, PrintStream error )
    {
        switch ( options.mode )
        {
            case CSV_TO_POSTGRES:
                return new CsvToPostgresConverter ( ).convert ( source, options.table, !options.noHeader );
            case POSTGRES_TO_CSV:
                return new PostgresToCsvConverter ( ).convert ( source );
            case MYSQL_TO_POSTGRES:
            {
                ConversionResult result = new MySqlToPostgresConverter ( ).convert ( source );
                printWarnings ( result, error );
                return result.getSql ( );
            }
            case POSTGRES_TO_MYSQL:
            {
                ConversionResult result = new PostgresToMySqlConverter ( ).convert ( source );
                printWarnings ( result, error );
                return result.getSql ( );
            }
            default:
                throw new IllegalArgumentException ( "Choose a supported conversion option." );
        }
    }

    private static void printWarnings ( ConversionResult result, PrintStream error )
    {
        for ( String warning : result.getWarnings ( ) )
        {
            error.println ( "WARNING: " + warning );
        }
    }

    private static void writeOutput ( String outputPath, String content, PrintStream output ) throws IOException
    {
        if ( "-".equals ( outputPath ) )
        {
            output.print ( content );
            return;
        }
        Files.writeString ( Path.of ( outputPath ), content, StandardCharsets.UTF_8 );
    }

    private static String usage ( )
    {
        return "Usage: anydb <conversion> [options]\n"
                + "\nConversions (choose exactly one):\n"
                + "  --csv-to-postgres      CSV file to PostgreSQL SQL script\n"
                + "  --postgres-to-csv      PostgreSQL INSERT statements to CSV\n"
                + "  --mysql-to-postgres    MySQL SQL to PostgreSQL SQL\n"
                + "  --postgres-to-mysql    PostgreSQL SQL to MySQL SQL\n"
                + "\nOptions:\n"
                + "  -i, --input FILE       Input file, or - for stdin (default: -)\n"
                + "  -o, --output FILE      Output file, or - for stdout (default: -)\n"
                + "      --table NAME       Target table for --csv-to-postgres (required)\n"
                + "      --no-header        Treat the first CSV row as data\n"
                + "  -h, --help             Show this help\n"
                + "\nExamples:\n"
                + "  anydb --csv-to-postgres -i people.csv --table public.people -o people.sql\n"
                + "  anydb --mysql-to-postgres -i schema.sql -o postgres.sql\n"
                + "  cat postgres.sql | anydb --postgres-to-csv > data.csv\n";
    }

    private enum Mode
    {
        CSV_TO_POSTGRES,
        POSTGRES_TO_CSV,
        MYSQL_TO_POSTGRES,
        POSTGRES_TO_MYSQL
    }

    private static final class Options
    {
        private Mode mode;
        private String input = "-";
        private String output = "-";
        private String table;
        private boolean noHeader;
        private boolean help;

        private void setMode ( Mode selectedMode )
        {
            if ( mode != null )
            {
                throw new IllegalArgumentException ( "Choose exactly one conversion option." );
            }
            mode = selectedMode;
        }
    }
}
