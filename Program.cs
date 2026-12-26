using GameVault.Data;
using Microsoft.EntityFrameworkCore;
using GameVault.Services;

var builder = WebApplication.CreateBuilder(args);
var envFileValues = ReadDotEnv(Path.Combine(builder.Environment.ContentRootPath, ".env"));
var envFileFallbacks = envFileValues
    .Where(setting => Environment.GetEnvironmentVariable(setting.Key) is null)
    .ToDictionary(setting => setting.Key, setting => setting.Value);
if (envFileFallbacks.Count > 0)
{
    builder.Configuration.AddInMemoryCollection(envFileFallbacks);
}

builder.Services.AddDbContext<ApplicationDbContext>(options =>
    options.UseSqlite(
        builder.Configuration.GetConnectionString("DefaultConnection")
    ));

builder.Services.AddHttpClient<RawgService>(client =>
{
    client.BaseAddress = new Uri("https://api.rawg.io/api/");
});

// Add services to the container.
builder.Services.AddControllersWithViews();

var app = builder.Build();

// Configure the HTTP request pipeline.
if (!app.Environment.IsDevelopment())
{
    app.UseExceptionHandler("/Home/Error");
    // The default HSTS value is 30 days. You may want to change this for production scenarios, see https://aka.ms/aspnetcore-hsts.
    app.UseHsts();
}

app.UseHttpsRedirection();
app.UseRouting();

app.UseAuthorization();

app.MapStaticAssets();

app.MapControllerRoute(
    name: "default",
    pattern: "{controller=Home}/{action=Index}/{id?}")
    .WithStaticAssets();


app.Run();

static Dictionary<string, string?> ReadDotEnv(string path)
{
    var values = new Dictionary<string, string?>(StringComparer.OrdinalIgnoreCase);
    if (!File.Exists(path)) return values;

    foreach (var rawLine in File.ReadLines(path))
    {
        var line = rawLine.Trim();
        if (line.Length == 0 || line.StartsWith('#')) continue;
        if (line.StartsWith("export ", StringComparison.OrdinalIgnoreCase)) line = line[7..].TrimStart();

        var separator = line.IndexOf('=');
        if (separator <= 0) continue;

        var name = line[..separator].Trim();
        var value = line[(separator + 1)..].Trim();
        if (value.Length >= 2 && ((value[0] == '"' && value[^1] == '"') || (value[0] == '\'' && value[^1] == '\'')))
        {
            value = value[1..^1];
        }

        if (name.Length > 0) values[name] = value;
    }

    return values;
}
