using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Net;
using System.Net.Cache;
using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;

[assembly: AssemblyTitle("Сборка Minecraft 26.4.1")]
[assembly: AssemblyProduct("Сборка Minecraft 26.4.1")]
[assembly: AssemblyVersion("1.0.0.0")]

enum Power { Full = 0, Medium = 1, Low = 2 }

class PackFile { public string Path; public string Url; public long Size; public string Sha512; }

// The pack: the newest one from GitHub, or the copy inside this program when GitHub cannot be reached.
static class Pack
{
    public static readonly UTF8Encoding Utf8 = new UTF8Encoding(false);
    static readonly Regex FilePath = new Regex(@"^(mods/[^/\\:*?""<>|]+\.jar|(shaderpacks|resourcepacks)/[^/\\:*?""<>|]+\.zip)$");
    static readonly Regex SettingPath = new Regex(@"^(config|shaderpacks)/[^\\:*?""<>|]+$");

    public static byte[] Zip = Resource("pack.zip");
    public static string TestBase;
    public static bool Online;
    static Dictionary<string, byte[]> all = Unpack(Zip);

    public static string Fabric { get { return Info(Text("info.txt"), "fabric"); } }
    public static int Version { get { return int.Parse(Info(Text("info.txt"), "version")); } }

    static byte[] Resource(string name)
    {
        using (var s = Assembly.GetExecutingAssembly().GetManifestResourceStream(name))
        using (var m = new MemoryStream()) { s.CopyTo(m); return m.ToArray(); }
    }

    // The pack's own mods travel inside the installer too, so installing works even when GitHub is blocked
    public static bool Inside(PackFile f, string to)
    {
        foreach (string name in new[] { "sborka.jar", "sueta-tela.jar", "zhitel.jar", "truba.jar" })
        {
            byte[] jar = Resource(name);
            if (jar.Length != f.Size || Sha512(new MemoryStream(jar)) != f.Sha512) continue;
            File.WriteAllBytes(to, jar);
            return true;
        }
        return false;
    }

    public static string Embedded(string name) { return Utf8.GetString(Resource(name)); }

    static Dictionary<string, byte[]> Unpack(byte[] zip)
    {
        var d = new Dictionary<string, byte[]>();
        using (var z = new ZipArchive(new MemoryStream(zip), ZipArchiveMode.Read))
            foreach (var e in z.Entries)
                using (var m = new MemoryStream())
                using (var s = e.Open()) { s.CopyTo(m); d[e.FullName] = m.ToArray(); }
        return d;
    }

    static string Info(string text, string key)
    {
        return text.Split('\n').Where(l => l.StartsWith(key + "=")).Select(l => l.Substring(key.Length + 1).Trim()).FirstOrDefault() ?? "";
    }

    static IEnumerable<string> Bases()
    {
        if (TestBase != null) return new[] { TestBase };
        string repo = Embedded("repo.txt").Trim();
        return new[] { "https://raw.githubusercontent.com/" + repo + "/main/", "https://cdn.jsdelivr.net/gh/" + repo + "@main/" };
    }

    public static IEnumerable<string> Urls(PackFile f)
    {
        return f.Url.StartsWith("gh:") ? Bases().Select(b => b + f.Url.Substring(3)) : new[] { f.Url };
    }

    public static HttpWebRequest Request(string url)
    {
        var q = (HttpWebRequest)WebRequest.Create(url);
        q.UserAgent = "sborka-installer/2.0";
        q.Timeout = q.ReadWriteTimeout = 20000;
        q.CachePolicy = new RequestCachePolicy(RequestCacheLevel.BypassCache);
        return q;
    }

    static byte[] Get(string path)
    {
        Exception last = null;
        foreach (string b in Bases())
            try
            {
                using (var a = Request(b + path).GetResponse())
                using (var i = a.GetResponseStream())
                using (var m = new MemoryStream()) { i.CopyTo(m); return m.ToArray(); }
            }
            catch (WebException e) { last = e; }
            catch (IOException e) { last = e; }
        throw last;
    }

    public static string Sha512(Stream s)
    {
        using (var h = SHA512.Create()) return BitConverter.ToString(h.ComputeHash(s)).Replace("-", "").ToLowerInvariant();
    }

    public static void Refresh()
    {
        try
        {
            string latest = Utf8.GetString(Get("latest.txt"));
            if (int.Parse(Info(latest, "version")) < Version) return;
            byte[] zip = Get(Info(latest, "path"));
            if (Sha512(new MemoryStream(zip)) != Info(latest, "sha512")) return;
            all = Unpack(zip);
            Zip = zip;
            Online = true;
        }
        catch (WebException) { }
        catch (IOException) { }
        catch (FormatException) { }
        catch (InvalidDataException) { }
    }

    public static byte[] Bytes(string name) { return all[name]; }
    public static string Text(string name) { return Utf8.GetString(all[name]); }

    public static List<string> Lines(string name) { return Lines(all[name]); }

    static List<string> Lines(byte[] data)
    {
        return Utf8.GetString(data).Split('\n').Select(l => l.TrimEnd('\r')).Where(l => l.Length > 0).ToList();
    }

    public static List<PackFile> Files() { return Files(all); }

    static List<PackFile> Files(Dictionary<string, byte[]> pack)
    {
        var list = Lines(pack["files.tsv"]).Select(l => l.Split('\t')).Select(p => new PackFile
        {
            Path = p[0], Url = p[1], Size = long.Parse(p[2]), Sha512 = p[3]
        }).ToList();
        foreach (var f in list)
        {
            if (!FilePath.IsMatch(f.Path) || !(f.Url.StartsWith("gh:") || f.Url.StartsWith("https://cdn.modrinth.com/")))
                throw new ApplicationException("Недопустимый файл в сборке: " + f.Path);
            f.Path = f.Path.Replace('/', '\\');
        }
        return list;
    }

    // Mods that an earlier version of this pack put there
    public static IEnumerable<string> InstalledBefore(string dir)
    {
        string old = Path.Combine(dir, @"sborka\installed.zip");
        try { return File.Exists(old) ? Files(Unpack(File.ReadAllBytes(old))).Select(f => Path.GetFileName(f.Path)).ToList() : new List<string>(); }
        catch (InvalidDataException) { return new List<string>(); }
        catch (KeyNotFoundException) { return new List<string>(); }
    }

    public static IEnumerable<KeyValuePair<string, byte[]>> Settings()
    {
        foreach (var e in all.Where(x => x.Key.StartsWith("overrides/")))
        {
            string path = e.Key.Substring(10);
            if (!SettingPath.IsMatch(path) || path.Split('/').Contains("..")) throw new ApplicationException("Недопустимый файл в сборке: " + path);
            yield return new KeyValuePair<string, byte[]>(path.Replace('/', '\\'), e.Value);
        }
    }
}

static class MinecraftFolder
{
    static readonly string[] Signs = { "versions", "options.txt", "launcher_profiles.json", "assets", "saves", "mods" };

    public static bool Looks(string dir)
    {
        return Directory.Exists(dir) && Signs.Any(s => File.Exists(Path.Combine(dir, s)) || Directory.Exists(Path.Combine(dir, s)));
    }

    // People often pick a folder one level above or below the right one.
    public static string Fix(string dir)
    {
        dir = dir.Trim().Trim('"').TrimEnd('\\', '/');
        if (dir.EndsWith(":")) return dir + "\\";
        string name = Path.GetFileName(dir).ToLowerInvariant();
        if ((name == "mods" || name == "versions" || name == "config" || name == "shaderpacks") && Looks(Path.GetDirectoryName(dir)))
            return Path.GetDirectoryName(dir);
        if (!Looks(dir))
            foreach (string sub in new[] { "game", ".minecraft", "minecraft", @"legacy\Minecraft\game" })
                if (Looks(Path.Combine(dir, sub))) return Path.Combine(dir, sub);
        return dir;
    }

    // Official launcher, TLauncher and most others share .minecraft; Legacy Launcher keeps its own folder.
    public static List<string> Found()
    {
        string app = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
        var all = new List<string> { Path.Combine(app, ".minecraft") };
        try { all.AddRange(Directory.GetDirectories(app, ".tlauncher*").Select(d => Path.Combine(d, @"legacy\Minecraft\game"))); }
        catch (UnauthorizedAccessException) { }
        var found = all.Where(Looks).OrderByDescending(LastPlayed).ToList();
        return found.Count > 0 ? found : all.Take(1).ToList();
    }

    // Prism, PollyMC and MultiMC take the Fabric version from the instance, not from the versions folder.
    public static bool IsInstance(string dir)
    {
        string up = Path.GetDirectoryName(dir);
        return up != null && File.Exists(Path.Combine(up, "mmc-pack.json"));
    }

    static DateTime LastPlayed(string dir)
    {
        string f = Path.Combine(dir, "options.txt");
        return File.Exists(f) ? File.GetLastWriteTimeUtc(f) : DateTime.MinValue;
    }

    public static bool GameRunning()
    {
        return Process.GetProcesses().Any(p =>
        {
            try { return p.ProcessName.StartsWith("java", StringComparison.OrdinalIgnoreCase) && p.MainWindowTitle.StartsWith("Minecraft"); }
            catch { return false; }
        });
    }
}

// servers.dat is uncompressed NBT: { servers: [ { name, ip, ... }, ... ] }
class ServerList
{
    readonly byte[] b;
    int p;
    ServerList(byte[] data) { b = data; }

    // Returns the new file with the server on top, or null if the address is already there.
    public static byte[] Add(byte[] old, string name, string ip)
    {
        var entry = new List<byte>();
        foreach (var kv in new[] { new[] { "name", name }, new[] { "ip", ip } })
        {
            entry.Add(8); Str(entry, kv[0]); Str(entry, kv[1]);
        }
        entry.Add(0);
        if (old == null || old.Length == 0)
        {
            var all = new List<byte> { 10, 0, 0, 9 };
            Str(all, "servers"); all.Add(10); Int(all, 1); all.AddRange(entry); all.Add(0);
            return all.ToArray();
        }

        var r = new ServerList(old);
        if (r.Byte() != 10) throw new FormatException();
        r.Str();
        int start = r.p, list = -1, count = 0;
        for (int t; (t = r.Byte()) != 0;)
        {
            string key = r.Str();
            if (t != 9 || key != "servers") { r.Skip(t); continue; }
            list = r.p;
            int et = r.Byte();
            count = r.Int();
            if (count > 0 && et != 10) throw new FormatException();
            for (int i = 0; i < count; i++)
                for (int k; (k = r.Byte()) != 0;)
                {
                    string field = r.Str();
                    if (k == 8) { if (r.Str().Trim().ToLowerInvariant().Replace(":25565", "") == ip && field == "ip") return null; }
                    else r.Skip(k);
                }
        }
        if (r.p != old.Length) throw new FormatException();

        var res = new List<byte>();
        if (list < 0) { res.AddRange(old.Take(start)); res.Add(9); Str(res, "servers"); }
        else res.AddRange(old.Take(list));
        res.Add(10); Int(res, count + 1); res.AddRange(entry);
        res.AddRange(old.Skip(list < 0 ? start : list + 5));
        return res.ToArray();
    }

    static void Str(List<byte> o, string s)
    {
        byte[] d = Encoding.UTF8.GetBytes(s);
        o.Add((byte)(d.Length >> 8)); o.Add((byte)d.Length); o.AddRange(d);
    }

    static void Int(List<byte> o, int v) { for (int i = 24; i >= 0; i -= 8) o.Add((byte)(v >> i)); }

    int Byte() { return b[p++]; }
    int Int() { int v = 0; for (int i = 0; i < 4; i++) v = v << 8 | b[p++]; return v; }
    string Str() { int n = Byte() << 8 | Byte(); string s = Encoding.UTF8.GetString(b, p, n); p += n; return s; }
    void Move(long n) { if (n < 0 || p + n > b.Length) throw new FormatException(); p += (int)n; }

    void Skip(int t)
    {
        switch (t)
        {
            case 1: Move(1); break;
            case 2: Move(2); break;
            case 3: case 5: Move(4); break;
            case 4: case 6: Move(8); break;
            case 7: Move(Int()); break;
            case 8: Str(); break;
            case 11: Move(4L * Int()); break;
            case 12: Move(8L * Int()); break;
            case 9: { int et = Byte(), n = Int(); for (int i = 0; i < n; i++) Skip(et); break; }
            case 10: for (int k; (k = Byte()) != 0;) { Str(); Skip(k); } break;
            default: throw new FormatException();
        }
    }
}

class Installer
{
    public string Dir;
    public Power Power = Power.Full;
    public Action<string, int> Report = delegate { };
    public string Backup;
    public bool BackupUsed;
    public bool ServerListed;
    public static readonly string[] Server = Pack.Embedded("server.txt").Trim().Split('\t'); // name, address

    List<PackFile> files = Pack.Files();

    // Looks for the newest version of the pack before anything else
    public void Prepare()
    {
        Report("Ищу свежую версию сборки", 0);
        Pack.Refresh();
        files = Pack.Files();
    }

    public List<string> ForeignMods() { return OldMods(Pack.InstalledBefore(Dir)); }

    List<string> OldMods(IEnumerable<string> notCounted)
    {
        string mods = Path.Combine(Dir, "mods");
        if (!Directory.Exists(mods)) return new List<string>();
        var ours = new HashSet<string>(files.Select(f => Path.GetFileName(f.Path)).Concat(notCounted), StringComparer.OrdinalIgnoreCase);
        return Directory.GetFiles(mods, "*.jar").Where(f => !ours.Contains(Path.GetFileName(f))).ToList();
    }

    public void Run()
    {
        Backup = Path.Combine(Dir, "backup-sborka-" + DateTime.Now.ToString("yyyy-MM-dd_HH-mm-ss"));
        string temp = Path.Combine(Dir, ".sborka-download");
        Directory.CreateDirectory(temp);

        // 1. Everything is downloaded and checked first. Until this is done nothing of the player's is touched.
        var ready = new Dictionary<PackFile, string>();
        long total = files.Sum(f => f.Size), done = 0;
        foreach (PackFile f in files)
        {
            string name = Path.GetFileName(f.Path), target = Path.Combine(Dir, f.Path);
            Report("Скачиваю " + name, Percent(done, total));
            if (!Good(target, f))
            {
                string part = Path.Combine(temp, name);
                string near = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "files", name);
                if (Good(near, f)) File.Copy(near, part, true);
                else if (!Good(part, f) && !Pack.Inside(f, part)) Download(f, part, done, total);
                ready[f] = part;
            }
            done += f.Size;
        }

        // 2. Mods and shader
        Report("Ставлю моды", 92);
        foreach (string old in OldMods(new string[0])) MoveToBackup(old);
        foreach (var pair in ready)
        {
            string target = Path.Combine(Dir, pair.Key.Path);
            Directory.CreateDirectory(Path.GetDirectoryName(target));
            if (File.Exists(target)) MoveToBackup(target);
            File.Move(pair.Value, target);
        }

        // 3. Settings
        Report("Настраиваю моды", 95);
        WriteConfigs();
        Report("Настраиваю бинды и графику", 97);
        WriteOptions();

        AddServer();

        // 4. Fabric: the launcher downloads the game itself from this description
        Report("Добавляю версию Fabric", 98);
        if (!MinecraftFolder.IsInstance(Dir))
        {
            string ver = Path.Combine(Dir, "versions", Pack.Fabric, Pack.Fabric + ".json");
            if (!File.Exists(ver)) Write(ver, Pack.Text("fabric.json"));
            AddLauncherProfile();
        }

        // The update mod compares new versions with this copy
        string state = Path.Combine(Dir, @"sborka\installed.zip");
        Directory.CreateDirectory(Path.GetDirectoryName(state));
        File.WriteAllBytes(state, Pack.Zip);

        try { Directory.Delete(temp, true); } catch (IOException) { }
        Report("Готово", 100);
    }

    static int Percent(long done, long total) { return (int)(done * 90 / total); }

    static bool Good(string path, PackFile f)
    {
        if (!File.Exists(path) || new FileInfo(path).Length != f.Size) return false;
        using (var s = File.OpenRead(path)) return Pack.Sha512(s) == f.Sha512;
    }

    void Download(PackFile f, string to, long done, long total)
    {
        string name = Path.GetFileName(f.Path);
        Exception last = null;
        foreach (string url in Enumerable.Repeat(Pack.Urls(f), 3).SelectMany(u => u))
        {
            try
            {
                using (var a = Pack.Request(url).GetResponse())
                using (var i = a.GetResponseStream())
                using (var o = File.Create(to))
                {
                    var buf = new byte[81920];
                    long got = 0;
                    int n;
                    while ((n = i.Read(buf, 0, buf.Length)) > 0)
                    {
                        o.Write(buf, 0, n);
                        got += n;
                        Report("Скачиваю " + name, Percent(done + got, total));
                    }
                }
                if (Good(to, f)) return;
                last = new IOException("файл скачался с ошибкой");
            }
            catch (WebException e) { last = e; }
            catch (IOException e) { last = e; }
            Thread.Sleep(1500);
        }
        throw new ApplicationException("Не получилось скачать " + name + ".\n\n" +
            "Проверь интернет. Если сайт modrinth.com не открывается, включи VPN и запусти установку ещё раз: " +
            "уже скачанное не потеряется.\n\nТвоя папка Minecraft не изменена.\n\n(" + last.Message + ")");
    }

    string BackupPath(string path)
    {
        string to = Path.Combine(Backup, path.Substring(Dir.TrimEnd('\\').Length + 1));
        Directory.CreateDirectory(Path.GetDirectoryName(to));
        BackupUsed = true;
        return to;
    }

    void MoveToBackup(string path) { File.Move(path, BackupPath(path)); }

    void Write(string path, string text) { Write(path, Pack.Utf8.GetBytes(text)); }

    void Write(string path, byte[] data)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(path));
        if (File.Exists(path))
        {
            if (File.ReadAllBytes(path).SequenceEqual(data)) return;
            File.Copy(path, BackupPath(path), true);
        }
        File.WriteAllBytes(path, data);
    }

    void WriteConfigs()
    {
        foreach (var e in Pack.Settings())
        {
            byte[] data = e.Value;
            if (e.Key == @"config\iris.properties")
                data = Pack.Utf8.GetBytes(Pack.Utf8.GetString(data).Replace("enableShaders=true", "enableShaders=" + (Power == Power.Low ? "false" : "true")));
            Write(Path.Combine(Dir, e.Key), data);
        }
    }

    // Lines that keep their meaning between game versions and belong to the player, not to the pack.
    static bool Personal(string key)
    {
        return key.StartsWith("soundCategory_") || key.StartsWith("modelPart_") || new[] {
            "mouseSensitivity", "fov", "lang", "guiScale", "mainHand", "maxFps", "enableVsync", "fullscreen",
            "invertYMouse", "soundDevice", "showSubtitles", "chatScale", "chatWidth", "bobView" }.Contains(key);
    }

    void WriteOptions()
    {
        string path = Path.Combine(Dir, "options.txt"), version = Pack.Text("version.txt").Trim();
        var order = new List<string>();
        var map = new Dictionary<string, string>();
        Action<string> put = line =>
        {
            int i = line.IndexOf(':');
            if (i <= 0) return;
            string k = line.Substring(0, i);
            if (!map.ContainsKey(k)) order.Add(k);
            map[k] = line.Substring(i + 1);
        };

        put("version:" + version);
        if (File.Exists(path))
        {
            var old = File.ReadAllLines(path, Pack.Utf8);
            bool same = old.Contains("version:" + version);
            foreach (string l in old)
            {
                int i = l.IndexOf(':');
                if (i > 0 && l.Substring(0, i) != "version" && (same || Personal(l.Substring(0, i)) ||
                    (l.StartsWith("key_") && l.Substring(i + 1).StartsWith("key.")))) put(l);
            }
        }
        else put("lang:ru_ru");

        foreach (string l in Pack.Lines("binds.txt")) put(l);
        foreach (string l in Pack.Lines("graphics.txt")) put(l);
        if (Power == Power.Medium) { put("renderDistance:12"); put("simulationDistance:8"); }
        if (Power == Power.Low) { put("renderDistance:8"); put("simulationDistance:6"); }
        Write(path, string.Join("\n", order.Select(k => k + ":" + map[k])) + "\n");
    }

    // A list that cannot be read is left exactly as it is.
    void AddServer()
    {
        string path = Path.Combine(Dir, "servers.dat");
        try
        {
            byte[] data = ServerList.Add(File.Exists(path) ? File.ReadAllBytes(path) : null, Server[0], Server[1]);
            if (data != null) Write(path, data);
            ServerListed = true;
        }
        catch (FormatException) { }
        catch (IndexOutOfRangeException) { }
        catch (ArgumentException) { }
    }

    void AddLauncherProfile()
    {
        foreach (string file in new[] { "launcher_profiles.json", "launcher_profiles_microsoft_store.json" })
        {
            string path = Path.Combine(Dir, file);
            if (!File.Exists(path)) continue;
            var js = new JavaScriptSerializer { MaxJsonLength = int.MaxValue };
            Dictionary<string, object> root;
            try { root = js.Deserialize<Dictionary<string, object>>(File.ReadAllText(path, Pack.Utf8)); }
            catch (ArgumentException) { continue; }
            object p;
            if (root == null || !root.TryGetValue("profiles", out p) || !(p is Dictionary<string, object>)) continue;
            var profiles = (Dictionary<string, object>)p;
            if (profiles.Values.OfType<Dictionary<string, object>>().Any(x => x.ContainsKey("lastVersionId") && (x["lastVersionId"] as string) == Pack.Fabric)) continue;
            string now = DateTime.UtcNow.ToString("yyyy-MM-dd'T'HH:mm:ss.fff'Z'");
            profiles["sborka-26.4.1"] = new Dictionary<string, object> {
                { "name", "Сборка 26.4.1" }, { "type", "custom" }, { "created", now }, { "lastUsed", now },
                { "icon", "Grass" }, { "lastVersionId", Pack.Fabric }, { "javaArgs", "-Xmx" + MemoryGb() + "G" } };
            Write(path, js.Serialize(root));
        }
    }

    static int MemoryGb()
    {
        ulong gb = new Microsoft.VisualBasic.Devices.ComputerInfo().TotalPhysicalMemory >> 30;
        return gb >= 15 ? 6 : gb >= 7 ? 4 : 3;
    }
}

class MainForm : Form
{
    readonly ComboBox path = new ComboBox { DropDownStyle = ComboBoxStyle.DropDown };
    readonly Button browse = new Button(), go = new Button();
    readonly ComboBox power = new ComboBox();
    readonly ProgressBar bar = new ProgressBar();
    readonly Label status = new Label();
    readonly BackgroundWorker work = new BackgroundWorker { WorkerReportsProgress = true };
    Installer job;
    Action next;

    public MainForm()
    {
        SuspendLayout();
        AutoScaleDimensions = new SizeF(96F, 96F);
        AutoScaleMode = AutoScaleMode.Dpi;
        Font = new Font("Segoe UI", 9.75F);
        Text = "Сборка Minecraft";
        ClientSize = new Size(540, 338);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.White;
        try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

        Add(new Label { Text = "Сборка Minecraft 26.4.1", Font = new Font("Segoe UI Semibold", 15F) }, 24, 18, 490, 32);
        Add(new Label { Text = "Скачает моды с Modrinth, поставит Fabric, шейдер, настройки и бинды. Старые моды и настройки сохранятся в отдельной папке.", ForeColor = Color.DimGray }, 24, 52, 490, 40);
        Add(new Label { Text = "Папка Minecraft" }, 24, 104, 300, 20);
        path.Items.AddRange(MinecraftFolder.Found().ToArray());
        path.SelectedIndex = 0;
        Add(path, 24, 126, 392, 26);
        browse.Text = "Обзор…";
        Add(browse, 424, 125, 92, 27);
        Add(new Label { Text = "Графика" }, 24, 166, 300, 20);
        power.DropDownStyle = ComboBoxStyle.DropDownList;
        power.Items.AddRange(new object[] {
            "Как в сборке: шейдер, 24 чанка (мощный ПК)", "Средний ПК: шейдер, 12 чанков", "Слабый ПК: без шейдера, 8 чанков" });
        power.SelectedIndex = 0;
        Add(power, 24, 188, 492, 26);
        status.Text = "Закрой Minecraft и лаунчер, затем нажми «Установить».";
        status.ForeColor = Color.DimGray;
        status.AutoEllipsis = true;
        Add(status, 24, 228, 492, 20);
        Add(bar, 24, 252, 492, 12);
        go.Text = "Установить";
        go.Font = new Font("Segoe UI Semibold", 10.5F);
        Add(go, 24, 280, 492, 38);
        AcceptButton = go;
        ResumeLayout(false);
        PerformLayout();

        browse.Click += delegate
        {
            using (var d = new FolderBrowserDialog { Description = "Выбери папку Minecraft", SelectedPath = path.Text, ShowNewFolderButton = false })
                if (d.ShowDialog(this) == DialogResult.OK) path.Text = MinecraftFolder.Fix(d.SelectedPath);
        };
        go.Click += delegate { Start(); };
        work.DoWork += (s, e) => ((Action)e.Argument)();
        work.ProgressChanged += (s, e) => { bar.Value = e.ProgressPercentage; status.Text = (string)e.UserState; };
        work.RunWorkerCompleted += Finished;
        FormClosing += (s, e) =>
        {
            if (work.IsBusy && !Ask("Установка ещё идёт. Точно закрыть?")) e.Cancel = true;
        };
    }

    void Add(Control c, int x, int y, int w, int h)
    {
        c.SetBounds(x, y, w, h);
        Controls.Add(c);
    }

    bool Ask(string text)
    {
        return MessageBox.Show(this, text, Text, MessageBoxButtons.YesNo, MessageBoxIcon.Question) == DialogResult.Yes;
    }

    void Start()
    {
        string dir;
        try { dir = Path.GetFullPath(MinecraftFolder.Fix(path.Text)); }
        catch (Exception) { MessageBox.Show(this, "Не понимаю этот путь. Нажми «Обзор…» и выбери папку.", Text, MessageBoxButtons.OK, MessageBoxIcon.Warning); return; }
        path.Text = dir;
        if (!MinecraftFolder.Looks(dir) &&
            !Ask("Это не похоже на папку Minecraft:\n" + dir + "\n\nОбычно в ней есть папка versions или файл options.txt. Всё равно установить сюда?")) return;
        while (MinecraftFolder.GameRunning())
            if (MessageBox.Show(this, "Minecraft сейчас запущен. Закрой игру и нажми «Повтор».", Text, MessageBoxButtons.RetryCancel, MessageBoxIcon.Warning) != DialogResult.Retry) return;

        job = new Installer { Dir = dir, Power = (Power)power.SelectedIndex };
        job.Report = (t, p) => work.ReportProgress(p, t);
        SetBusy(true);
        next = Install;
        work.RunWorkerAsync(new Action(job.Prepare));
    }

    void Install()
    {
        int old = 0;
        try { old = job.ForeignMods().Count; } catch (IOException) { } catch (UnauthorizedAccessException) { }
        if (old > 0 && !Ask("В папке mods уже есть другие моды: " + old + ".\n\nВместе со сборкой они могут не запуститься, поэтому я перенесу их в папку backup-sborka. Ничего не удалится. Продолжить?"))
        {
            SetBusy(false);
            status.Text = "Установка отменена.";
            return;
        }
        next = Done;
        work.RunWorkerAsync(new Action(job.Run));
    }

    void SetBusy(bool on)
    {
        path.Enabled = browse.Enabled = power.Enabled = go.Enabled = !on;
        go.Text = on ? "Устанавливаю…" : "Установить";
    }

    void Finished(object s, RunWorkerCompletedEventArgs e)
    {
        if (e.Error == null) { next(); return; }
        SetBusy(false);
        bar.Value = 0;
        status.Text = "Установка не закончена.";
        string why = e.Error is UnauthorizedAccessException ? "Нет доступа к папке. Закрой игру и лаунчер и попробуй ещё раз.\n\n(" + e.Error.Message + ")" : e.Error.Message;
        MessageBox.Show(this, why, Text, MessageBoxButtons.OK, MessageBoxIcon.Error);
    }

    void Done()
    {
        SetBusy(false);
        status.Text = "Готово! Установлена версия " + Pack.Version + ".";
        string how = MinecraftFolder.IsInstance(job.Dir)
            ? "1. Открой лаунчер.\n2. В настройках этой сборки выбери Minecraft 26.4.1 и Fabric Loader 0.20.1.\n3. Запусти игру."
            : "1. Открой лаунчер (если он был открыт, перезапусти его).\n2. Выбери версию «" + Pack.Fabric + "».\n3. Запусти игру. Первый запуск дольше обычного.";
        how += job.ServerListed
            ? "\n4. Сервер «" + Installer.Server[0] + "» уже есть в сетевой игре."
            : "\n4. Добавь в сетевой игре сервер: " + Installer.Server[1];
        MessageBox.Show(this, "Сборка установлена.\n\n" + how +
            (job.BackupUsed ? "\n\nСтарые моды и настройки лежат в папке:\n" + job.Backup : ""), Text, MessageBoxButtons.OK, MessageBoxIcon.Information);
    }
}

static class Program
{
    [STAThread]
    static int Main(string[] args)
    {
        ServicePointManager.SecurityProtocol |= (SecurityProtocolType)3072; // TLS 1.2
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);

        // Quiet mode: --dir <folder> [--power 0|1|2] --log <file>
        int at = Array.IndexOf(args, "--dir");
        if (at >= 0)
        {
            var log = new StringBuilder();
            var job = new Installer { Dir = Path.GetFullPath(args[at + 1]) };
            int pw = Array.IndexOf(args, "--power");
            if (pw >= 0) job.Power = (Power)int.Parse(args[pw + 1]);
            string prev = "";
            job.Report = (t, p) => { if (t != prev) log.AppendLine(p + "% " + t); prev = t; };
            int code = 0;
            int bs = Array.IndexOf(args, "--base");
            if (bs >= 0) Pack.TestBase = args[bs + 1];
            try { job.Prepare(); log.AppendLine("pack version " + Pack.Version + ", from GitHub: " + Pack.Online); job.Run(); log.AppendLine("server listed: " + job.ServerListed); log.AppendLine("backup: " + (job.BackupUsed ? job.Backup : "none")); }
            catch (Exception e) { log.AppendLine("ERROR " + e.GetType().Name + ": " + e.Message); code = 1; }
            int lg = Array.IndexOf(args, "--log");
            if (lg >= 0) File.WriteAllText(args[lg + 1], log.ToString(), Pack.Utf8);
            return code;
        }
#if SHOT
        using (var f = new MainForm())
        {
            f.Show(); Application.DoEvents();
            using (var b = new Bitmap(f.Width, f.Height)) { f.DrawToBitmap(b, new Rectangle(0, 0, f.Width, f.Height)); b.Save(args[0]); }
        }
        return 0;
#else
        Application.Run(new MainForm());
        return 0;
#endif
    }
}
