using System;
using System.Diagnostics;
using System.Text.RegularExpressions;

internal static class RustcHostLink
{
    private static string Quote(string argument)
    {
        return "\"" + Regex.Replace(argument, "(\\\\*)(\"|$)", match =>
            match.Groups[1].Value + match.Groups[1].Value +
            (match.Groups[2].Value == "\"" ? "\\\"" : "")) + "\"";
    }

    public static int Main(string[] args)
    {
        var target = "x86_64-pc-windows-gnu";
        var compiling = false;
        for (var i = 1; i < args.Length; i++)
        {
            if (args[i] == "--target" && i + 1 < args.Length) target = args[++i];
            else if (args[i].StartsWith("--target=", StringComparison.Ordinal)) target = args[i].Substring(9);
            else if (args[i] == "--crate-name") compiling = true;
        }

        var arguments = string.Join(" ", Array.ConvertAll(args, Quote), 1, args.Length - 1);
        if (compiling && target == "x86_64-pc-windows-gnu")
        {
            var libraries = Environment.GetEnvironmentVariable("EON_RUST_HOST_LIBRARIES");
            arguments += " -C link-self-contained=yes -L " + Quote("native=" + libraries);
        }

        using (var rustc = Process.Start(new ProcessStartInfo(args[0], arguments) { UseShellExecute = false }))
        {
            rustc.WaitForExit();
            return rustc.ExitCode;
        }
    }
}
