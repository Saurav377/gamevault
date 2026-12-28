
using System.Net.Http.Json;
using System.Text.Json.Serialization;

namespace GameVault.Services;

public class RawgService
{
    private readonly HttpClient _httpClient;
    private readonly string _apiKey;

    public RawgService(HttpClient httpClient, IConfiguration configuration)
    {
        _httpClient = httpClient;
        _apiKey = configuration["RAWG_API_KEY"]
            ?? throw new InvalidOperationException(
                "RAWG_API_KEY is not configured."
            );
    }

    public async Task<List<RawgGame>> SearchGamesAsync(string search)
    {
        if (string.IsNullOrWhiteSpace(search))
            return new List<RawgGame>();

        string url =
            $"games?key={Uri.EscapeDataString(_apiKey)}" +
            $"&search={Uri.EscapeDataString(search)}" +
            "&page_size=12";

        var response = await _httpClient.GetFromJsonAsync<RawgSearchResponse>(url);

        return response?.Results ?? new List<RawgGame>();
    }


    public async Task<RawgGame?> GetGameDetailsAsync(int rawgId)
    {
        string url = $"games/{rawgId}?key={Uri.EscapeDataString(_apiKey)}";

        return await _httpClient.GetFromJsonAsync<RawgGame>(url);
    }

    public async Task<List<RawgGame>> GetTrendingGamesAsync()
    {
        string url =
            $"games?key={Uri.EscapeDataString(_apiKey)}" +
            "&ordering=-added" +
            "&page_size=12";

        var response =
            await _httpClient.GetFromJsonAsync<RawgSearchResponse>(url);

        return response?.Results ?? new List<RawgGame>();
    }

}

public class RawgSearchResponse
{
    [JsonPropertyName("results")]
    public List<RawgGame> Results { get; set; } = new();
}


public class RawgGame
{
    [JsonPropertyName("id")]
    public int Id { get; set; }

    [JsonPropertyName("name")]
    public string Name { get; set; } = string.Empty;

    [JsonPropertyName("background_image")]
    public string? BackgroundImage { get; set; }

    [JsonPropertyName("released")]
    public string? Released { get; set; }

    [JsonPropertyName("metacritic")]
    public int? Metacritic { get; set; }

    [JsonPropertyName("rating")]
    public double? Rating { get; set; }

    [JsonPropertyName("description_raw")]
    public string? Description { get; set; }

    [JsonPropertyName("genres")]
    public List<RawgNamedItem> Genres { get; set; } = new();

    [JsonPropertyName("developers")]
    public List<RawgNamedItem> Developers { get; set; } = new();

    [JsonPropertyName("publishers")]
    public List<RawgNamedItem> Publishers { get; set; } = new();
}

public class RawgNamedItem
{
    [JsonPropertyName("name")]
    public string Name { get; set; } = string.Empty;
}



