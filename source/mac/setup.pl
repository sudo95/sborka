#!/usr/bin/perl
# File work for the macOS installer. Only modules that ship with macOS's own Perl.
#   setup.pl check   <file> <size> <sha512>            exit 0 if the file is intact
#   setup.pl list                                      checks the pack's file list
#   setup.pl fabric                                    prints the Fabric version
#   setup.pl install <minecraft dir> <shader 0|1> <memory bytes>
use strict;
use warnings;
use utf8;
use Digest::SHA;
use File::Basename;
use File::Copy qw(copy move);
use File::Path qw(make_path remove_tree);
use JSON::PP;
use POSIX qw(strftime);

my $here = dirname(__FILE__);
my $cmd    = shift @ARGV;
binmode(STDOUT, ':raw');

sub slurp {
    my ($f) = @_;
    open(my $h, '<:raw', $f) or die "cannot read $f: $!\n";
    local $/;
    my $d = <$h>;
    return defined $d ? $d : '';
}
sub report {    # Russian text plus a raw path
    my ($text, $raw) = @_;
    utf8::encode($text);
    print "$text$raw\n";
}
sub lines { return grep { length } map { s/\r$//r } split /\n/, slurp($_[0]) }

if ($cmd eq 'check') {
    my ($f, $size, $sha) = @ARGV;
    exit 1 unless -f $f && -s $f == $size;
    exit(Digest::SHA->new(512)->addfile($f, 'b')->hexdigest eq $sha ? 0 : 1);
}

my ($FABRIC) = map { /^fabric=([\w.+-]+)$/ ? $1 : () } lines("$here/info.txt");
die "no fabric version\n" unless $FABRIC;
if ($cmd eq 'fabric') { print $FABRIC; exit 0 }

# Paths from the pack may only point into these folders
for (lines("$here/files.tsv")) {
    my ($path, $url) = split /\t/;
    die "bad file in the pack: $path\n"
        unless $path =~ m{^(mods/[^/\\:*?"<>|]+\.jar|(shaderpacks|resourcepacks)/[^/\\:*?"<>|]+\.zip)$} && $url =~ m{^(gh:|https://cdn\.modrinth\.com/)};
}
if ($cmd eq 'list') { exit 0 }

my ($dir, $shader, $memory) = @ARGV;
my $backup = "$dir/backup-sborka-" . strftime('%Y-%m-%d_%H-%M-%S', localtime);
my $backed = 0;

sub backup_path {
    my ($path) = @_;
    my $to = $backup . substr($path, length $dir);
    make_path(dirname($to));
    $backed = 1;
    return $to;
}
sub to_backup { my ($p) = @_; move($p, backup_path($p)) or die "cannot move $p: $!\n" }

sub put_file {
    my ($path, $data) = @_;
    make_path(dirname($path));
    if (-e $path) {
        return if slurp($path) eq $data;
        copy($path, backup_path($path)) or die "cannot back up $path: $!\n";
    }
    open(my $h, '>:raw', $path) or die "cannot write $path: $!\n";
    print {$h} $data or die "cannot write $path: $!\n";
    close($h) or die "cannot write $path: $!\n";
}

# 1. Mods and shader: foreign mods go to the backup, downloaded files take their place
my @files = map { (split /\t/)[0] } lines("$here/files.tsv");
my %ours = map { lc(basename($_)) => 1 } @files;
if (opendir(my $mods, "$dir/mods")) {
    my @there = grep { /\.jar$/i && !/^\._/ && !$ours{ lc $_ } } readdir $mods;
    closedir $mods;
    to_backup("$dir/mods/$_") for @there;
}
for my $f (@files) {
    my $new = "$dir/.sborka-download/" . basename($f);
    next unless -f $new;
    make_path(dirname("$dir/$f"));
    to_backup("$dir/$f") if -e "$dir/$f";
    move($new, "$dir/$f") or die "cannot move $new: $!\n";
}

# 2. Mod settings
sub walk {
    my ($rel) = @_;
    opendir(my $h, "$here/overrides$rel") or die "$!\n";
    my @names = grep { !/^\.\.?$/ } readdir $h;
    closedir $h;
    for my $n (@names) {
        if (-d "$here/overrides$rel/$n") { walk("$rel/$n"); next }
        my $data = slurp("$here/overrides$rel/$n");
        $data =~ s/enableShaders=true/enableShaders=false/ if $n eq 'iris.properties' && !$shader;
        put_file("$dir$rel/$n", $data);
    }
}
for my $top (qw(config shaderpacks)) { walk("/$top") if -d "$here/overrides/$top" }

# 3. options.txt: the player's own lines stay, binds and graphics come from the pack
{
    my (%map, @order);
    my $put = sub {
        my ($k, $v) = $_[0] =~ /^([^:]+):(.*)$/s or return;
        push @order, $k unless exists $map{$k};
        $map{$k} = $v;
    };
    my ($version) = lines("$here/version.txt");
    my %own = map { $_ => 1 } qw(mouseSensitivity fov lang guiScale mainHand maxFps enableVsync fullscreen
        invertYMouse soundDevice showSubtitles chatScale chatWidth bobView);
    $put->("version:$version");
    if (-e "$dir/options.txt") {
        my @old = lines("$dir/options.txt");
        my $same = grep { $_ eq "version:$version" } @old;
        for my $l (@old) {
            my ($k, $v) = $l =~ /^([^:]+):(.*)$/ or next;
            next if $k eq 'version';
            $put->($l) if $same || $own{$k} || $k =~ /^(soundCategory|modelPart)_/ || ($k =~ /^key_/ && $v =~ /^key\./);
        }
    }
    else { $put->('lang:ru_ru') }
    $put->($_) for lines("$here/binds.txt"), lines("$here/graphics.txt");
    $put->($_) for $shader ? ('renderDistance:12', 'simulationDistance:8') : ('renderDistance:8', 'simulationDistance:6');
    $put->('ctrlClickEmulatesRightClick:false');    # Ctrl is sneak here, so Ctrl + click must stay a normal click
    put_file("$dir/options.txt", join('', map { "$_:$map{$_}\n" } @order));
}

# 4. Server list (servers.dat, uncompressed NBT). A list that cannot be read is left exactly as it is.
{
    my ($name, $ip) = split /\t/, (lines("$here/server.txt"))[0];
    my $str   = sub { pack('n/a*', $_[0]) };
    my $entry = "\x08" . $str->('name') . $str->($name) . "\x08" . $str->('ip') . $str->($ip) . "\0";
    my $path  = "$dir/servers.dat";
    my $old   = -e $path ? slurp($path) : '';
    my $done  = eval {
        if ($old eq '') {
            put_file($path, "\x0a\0\0\x09" . $str->('servers') . "\x0a" . pack('N', 1) . $entry . "\0");
            return 1;
        }
        my $p = 0;
        my $take = sub { my $n = shift; die "short\n" if $p + $n > length $old; $p += $n; substr($old, $p - $n, $n) };
        my $byte = sub { ord $take->(1) };
        my $int  = sub { unpack 'N', $take->(4) };
        my $text = sub { $take->(unpack 'n', $take->(2)) };
        my $skip;
        $skip = sub {
            my $t = shift;
            my %fix = (1 => 1, 2 => 2, 3 => 4, 4 => 8, 5 => 4, 6 => 8);
            if    ($fix{$t}) { $take->($fix{$t}) }
            elsif ($t == 7)  { $take->($int->()) }
            elsif ($t == 8)  { $text->() }
            elsif ($t == 9)  { my $e = $byte->(); my $n = $int->(); $skip->($e) for 1 .. $n }
            elsif ($t == 10) { while (my $k = $byte->()) { $text->(); $skip->($k) } }
            elsif ($t == 11) { $take->(4 * $int->()) }
            elsif ($t == 12) { $take->(8 * $int->()) }
            else             { die "tag $t\n" }
        };
        die "root\n" unless $byte->() == 10;
        $text->();
        my ($start, $list, $count, $known) = ($p, -1, 0, 0);
        while (my $t = $byte->()) {
            my $key = $text->();
            if ($t != 9 || $key ne 'servers') { $skip->($t); next }
            $list = $p;
            my $e = $byte->();
            $count = $int->();
            die "list\n" if $count && $e != 10;
            for (1 .. $count) {
                while (my $k = $byte->()) {
                    my $field = $text->();
                    if ($k == 8) { (my $v = lc $text->()) =~ s/^\s+|\s+$|:25565$//g; $known = 1 if $field eq 'ip' && $v eq $ip }
                    else         { $skip->($k) }
                }
            }
        }
        die "tail\n" if $p != length $old;
        return 1 if $known;
        my $head = $list < 0 ? substr($old, 0, $start) . "\x09" . $str->('servers') : substr($old, 0, $list);
        my $rest = substr($old, $list < 0 ? $start : $list + 5);
        put_file($path, $head . "\x0a" . pack('N', $count + 1) . $entry . $rest);
        return 1;
    };
    report($done ? 'Сервер уже есть в списке сетевой игры.' : 'Добавь в сетевой игре сервер: ', $done ? '' : $ip);
}

# 5. Fabric: the launcher downloads the game itself from this description
put_file("$dir/versions/$FABRIC/$FABRIC.json", slurp("$here/fabric.json")) unless -e "$dir/versions/$FABRIC/$FABRIC.json";
if (-e "$dir/launcher_profiles.json") {
    my $js   = JSON::PP->new->utf8->canonical;
    my $root = eval { $js->decode(slurp("$dir/launcher_profiles.json")) };
    if (ref $root eq 'HASH' && ref $root->{profiles} eq 'HASH'
        && !grep { ref $_ eq 'HASH' && ($_->{lastVersionId} || '') eq $FABRIC } values %{ $root->{profiles} }) {
        my $now = strftime('%Y-%m-%dT%H:%M:%S.000Z', gmtime);
        my $gb  = $memory / 2**30;
        $root->{profiles}{'sborka-26.4.1'} = {
            name => 'Сборка 26.4.1', type => 'custom', created => $now, lastUsed => $now, icon => 'Grass',
            lastVersionId => $FABRIC, javaArgs => '-Xmx' . ($gb >= 15 ? 6 : 4) . 'G' };
        put_file("$dir/launcher_profiles.json", $js->encode($root));
    }
}

# The update mod compares new versions with this copy
make_path("$dir/sborka");
copy("$here/pack.zip", "$dir/sborka/installed.zip") or die "cannot write $dir/sborka: $!\n";

remove_tree("$dir/.sborka-download");
report('Старые моды и настройки лежат в папке: ', $backup) if $backed;
